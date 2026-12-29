package tv.orbit.launcher;

import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.SocketException;
import java.net.URL;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

/** Daily XMLTV cache for the public channel list. Network and parsing stay on a bounded worker pool. */
final class LiveGuide implements AutoCloseable {
    static final class Programme {
        final String title;
        final long startMillis,endMillis;
        Programme(String title,long startMillis,long endMillis){
            this.title=title;
            this.startMillis=startMillis;
            this.endMillis=endMillis;
        }
    }

    static final class NowNext {
        final Programme now,next;
        NowNext(Programme now,Programme next){this.now=now;this.next=next;}
    }

    interface Clock { long now(); }
    interface Fetcher { List<Programme> get(int channel,String utcDate,int timeoutMillis) throws IOException; }
    interface ReadDeadline { boolean reached(IOException failure); }

    static final class DailyCache {
        private final Map<Key,List<Programme>> completed=new HashMap<>();
        private final Map<Key,List<Programme>> provisional=new HashMap<>();
        private final Map<Key,Failure> retries=new HashMap<>();
    }

    private static final long DAY=86_400_000L, BOUNDARY=90*60_000L;
    private static final long BACKOFF_MS=1000L, FAILURE_COOLDOWN_MS=30_000L, EXTENDED_COOLDOWN_MS=5*60_000L;
    private static final int FIRST_TIMEOUT_MS=3500, RETRY_TIMEOUT_MS=6000;
    private static final int MAX_BYTES=512*1024, MAX_PENDING=27, EXTEND_COOLDOWN_AFTER=3;
    private static final String XMLTV_END="</tv>";
    private static final Logger LOG=Logger.getLogger("OrbitLiveGuide");
    private static final TimeZone UTC=TimeZone.getTimeZone("UTC");
    private static final Pattern TIME=Pattern.compile("[0-9]{14} [+-](?:[01][0-9]|2[0-3])[0-5][0-9]");
    private static final NowNext EMPTY=new NowNext(null,null);
    private static final Map<String,Integer> CHANNELS=channels();
    private static final DailyCache RETAINED=new DailyCache();
    private static final ScheduledThreadPoolExecutor DEADLINES=deadlines();

    private final ScheduledExecutorService worker=Executors.newScheduledThreadPool(2);
    private final Executor callbackExecutor;
    private final Runnable onUpdated;
    private final Clock clock;
    private final Fetcher fetcher;
    private final DailyCache retained;
    private final Map<Key,List<Programme>> cache=new HashMap<>();
    private final Map<Key,List<Programme>> provisional=new HashMap<>();
    private final Map<Key,List<Programme>> timelines=new HashMap<>();
    private final Map<Key,Failure> retries=new HashMap<>();
    private final Set<Key> pending=new HashSet<>();
    private boolean closed;

    LiveGuide(Executor callbackExecutor,Runnable onUpdated){
        this(callbackExecutor,onUpdated,System::currentTimeMillis,LiveGuide::fetch,RETAINED);
    }

    LiveGuide(Executor callbackExecutor,Runnable onUpdated,Clock clock,Fetcher fetcher){
        this(callbackExecutor,onUpdated,clock,fetcher,new DailyCache());
    }

    LiveGuide(Executor callbackExecutor,Runnable onUpdated,Clock clock,Fetcher fetcher,DailyCache retained){
        this.callbackExecutor=callbackExecutor;
        this.onUpdated=onUpdated;
        this.clock=clock;
        this.fetcher=fetcher;
        this.retained=retained;
        synchronized(retained){
            long day=utcDay(clock.now());
            prune(retained.completed.keySet(),day);
            prune(retained.provisional.keySet(),day);
            prune(retained.retries.keySet(),day);
            cache.putAll(retained.completed);
            provisional.putAll(retained.provisional);
            retries.putAll(retained.retries);
        }
    }

    private static Map<String,Integer> channels(){
        Map<String,Integer> values=new HashMap<>();
        values.put("НТВ",5926);
        values.put("НТВ (+1)",7505);
        values.put("Россия 1",6091);
        values.put("Россия 1 (+1)",5903);
        values.put("Россия 24",5960);
        values.put("Культура",6227);
        values.put("360°",120259);
        values.put("RT Док",7501);
        values.put("Москва Доверие",6380);
        values.put("Арктика 24",574664);
        values.put("Запад 24",540843);
        return Collections.unmodifiableMap(values);
    }

    private static ScheduledThreadPoolExecutor deadlines(){
        ScheduledThreadPoolExecutor timer=new ScheduledThreadPoolExecutor(1,task->{
            Thread thread=new Thread(task,"OrbitGuideDeadline");
            thread.setDaemon(true);
            return thread;
        });
        timer.setRemoveOnCancelPolicy(true);
        return timer;
    }

    boolean supported(String channelTitle){return CHANNELS.containsKey(channelTitle);}

    synchronized boolean loading(String channelTitle,long nowMillis,TimeZone zone){
        Integer channel=CHANNELS.get(channelTitle);
        if(closed || channel==null)return false;
        long[] range=localDay(nowMillis,zone);
        for(long day=utcDay(range[0]);day<range[1];day+=DAY)
            if(pending.contains(new Key(channel,day)))return true;
        return false;
    }

    synchronized void request(String channelTitle){
        Integer channel=CHANNELS.get(channelTitle);
        if(closed || channel==null)return;
        long now=clock.now(), day=utcDay(now);
        prune(day);
        Key today=new Key(channel,day);
        queue(today,now);
        if(cache.containsKey(today) || retries.containsKey(today))requestBoundary(today,now);
    }

    synchronized void requestDay(String channelTitle,long nowMillis,TimeZone zone){
        Integer channel=CHANNELS.get(channelTitle);
        if(closed || channel==null)return;
        long now=clock.now();
        prune(utcDay(now));
        long[] range=localDay(nowMillis,zone);
        for(long day=utcDay(range[0]);day<range[1];day+=DAY)queue(new Key(channel,day),now);
    }

    synchronized NowNext current(String channelTitle,long nowMillis){
        Integer channel=CHANNELS.get(channelTitle);
        return channel==null?EMPTY:select(timeline(channel,utcDay(nowMillis)),nowMillis);
    }

    List<Programme> day(String channelTitle,long nowMillis){
        return day(channelTitle,nowMillis,UTC);
    }

    synchronized List<Programme> day(String channelTitle,long nowMillis,TimeZone zone){
        Integer channel=CHANNELS.get(channelTitle);
        if(channel==null)return Collections.emptyList();
        long[] range=localDay(nowMillis,zone);
        List<Programme> visible=new ArrayList<>();
        for(Programme programme:timeline(channel,utcDay(nowMillis)))
            if(programme.endMillis>range[0] && programme.startMillis<range[1])visible.add(programme);
        return Collections.unmodifiableList(visible);
    }

    private List<Programme> timeline(int channel,long day){
        Key view=new Key(channel,day);
        List<Programme> existing=timelines.get(view);
        if(existing!=null)return existing;
        TreeMap<Long,Programme> rows=new TreeMap<>();
        for(long published=day-DAY;published<=day+DAY;published+=DAY){
            Key key=new Key(channel,published);
            List<Programme> complete=cache.get(key);
            if(complete!=null)for(Programme row:complete)rows.put(row.startMillis,row);
            else {
                List<Programme> partial=provisional.get(key);
                if(partial!=null)for(Programme row:partial)
                    if(!rows.containsKey(row.startMillis))rows.put(row.startMillis,row);
            }
        }
        List<Programme> combined=new ArrayList<>(rows.values());
        timelines.put(view,combined);
        return combined;
    }

    static NowNext select(List<Programme> rows,long now){
        Programme current=null;
        for(Programme row:rows)
            if(row.startMillis<=now && now<row.endMillis)current=row;
        for(Programme row:rows)
            if(current==null?row.startMillis>now:row.startMillis>=current.endMillis)return new NowNext(current,row);
        return current==null?EMPTY:new NowNext(current,null);
    }

    private void requestBoundary(Key key,long now){
        NowNext programmes=select(timeline(key.channel,key.day),now);
        if(now-key.day<BOUNDARY && programmes.now==null)queue(new Key(key.channel,key.day-DAY),now);
        if(key.day+DAY-now<=BOUNDARY && programmes.next==null)queue(new Key(key.channel,key.day+DAY),now);
    }

    private void queue(Key key,long now){
        if(cache.containsKey(key) || pending.contains(key) || pending.size()>=MAX_PENDING)return;
        Failure retry=retries.get(key);
        if(retry!=null && retry.retryAt>now && retry.retryAt-now<=EXTENDED_COOLDOWN_MS)return;
        pending.add(key);
        worker.execute(()->load(key,false));
    }

    private void load(Key key,boolean repeated){
        long started=System.nanoTime();
        List<Programme> rows=null;
        PartialResponse partial=null;
        int status=0;
        String error="EmptySchedule";
        String transport="";
        try {
            SimpleDateFormat date=new SimpleDateFormat("yyyyMMdd",Locale.ROOT);
            date.setTimeZone(UTC);
            rows=fetcher.get(key.channel,date.format(new Date(key.day)),repeated?RETRY_TIMEOUT_MS:FIRST_TIMEOUT_MS);
            status=HttpsURLConnection.HTTP_OK;
        } catch(PartialResponse received) {
            status=HttpsURLConnection.HTTP_OK;
            partial=received;
        } catch(FetchFailure unavailable) {
            status=unavailable.status;
            transport=" stage="+unavailable.stage+" wire_bytes="+unavailable.wireBytes;
            Throwable cause=unavailable.getCause();
            error=cause==null?"HttpStatus":cause.getClass().getSimpleName();
        } catch(IOException | RuntimeException unavailable) {
            error=unavailable.getClass().getSimpleName();
        }
        boolean failed=rows==null || rows.isEmpty();
        long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started);
        String diagnostic="channel="+key.channel+" duration_ms="+elapsed+" status="+status+transport;
        if(partial!=null)LOG.info(diagnostic+" result=partial rows="+partial.rows.size()+" stage=body wire_bytes="+partial.wireBytes);
        else if(failed)LOG.warning(diagnostic+" error="+error);
        else LOG.info(diagnostic+" rows="+rows.size());
        synchronized(this) {
            if(closed)return;
            long now=clock.now(), today=utcDay(now);
            if(key.day<today-DAY || key.day>today+DAY) {
                pending.remove(key);
                return;
            }
            boolean improved=false;
            if(partial!=null) {
                List<Programme> existing=provisional.get(key);
                if(existing==null || partial.rows.size()>existing.size()) {
                    provisional.put(key,partial.rows);
                    synchronized(retained){
                        if(!retained.completed.containsKey(key))retained.provisional.put(key,partial.rows);
                        prune(retained.provisional.keySet(),today);
                    }
                    invalidateTimeline(key);
                    improved=true;
                }
            }
            if(failed && !repeated && (status<400 || status==408 || status>=500)) {
                worker.schedule(()->load(key,true),BACKOFF_MS,TimeUnit.MILLISECONDS);
                if(!improved){
                    if(key.day==today)requestBoundary(key,now);
                    return;
                }
            } else if(failed) {
                pending.remove(key);
                Failure previous=retries.get(key);
                Failure failure=new Failure(now,previous==null?1:previous.rounds+1);
                retries.put(key,failure);
                synchronized(retained){retained.retries.put(key,failure);}
            } else {
                pending.remove(key);
                provisional.remove(key);
                cache.put(key,rows);
                retries.remove(key);
                synchronized(retained){
                    retained.completed.put(key,rows);
                    retained.provisional.remove(key);
                    retained.retries.remove(key);
                    prune(retained.completed.keySet(),today);
                    prune(retained.provisional.keySet(),today);
                    prune(retained.retries.keySet(),today);
                }
                invalidateTimeline(key);
            }
            if(key.day==today)requestBoundary(key,now);
        }
        callbackExecutor.execute(()->{
            synchronized(this){if(closed)return;}
            onUpdated.run();
        });
    }

    private void invalidateTimeline(Key key){
        for(long affected=key.day-DAY;affected<=key.day+DAY;affected+=DAY)
            timelines.remove(new Key(key.channel,affected));
    }

    private void prune(long day){
        prune(cache.keySet(),day);
        prune(provisional.keySet(),day);
        prune(timelines.keySet(),day);
        prune(retries.keySet(),day);
    }

    private static void prune(Set<Key> keys,long day){
        Iterator<Key> it=keys.iterator();
        while(it.hasNext()){
            long cached=it.next().day;
            if(cached<day-DAY || cached>day+DAY)it.remove();
        }
    }

    @Override public synchronized void close(){
        closed=true;
        worker.shutdownNow();
        pending.clear();
        retries.clear();
        cache.clear();
        provisional.clear();
        timelines.clear();
    }

    private static long utcDay(long date){
        long remainder=date%DAY;
        return date-remainder-(remainder<0?DAY:0);
    }

    private static long[] localDay(long date,TimeZone zone){
        Calendar day=Calendar.getInstance(zone,Locale.ROOT);
        day.setTimeInMillis(date);
        day.set(Calendar.HOUR_OF_DAY,0);
        day.set(Calendar.MINUTE,0);
        day.set(Calendar.SECOND,0);
        day.set(Calendar.MILLISECOND,0);
        long start=day.getTimeInMillis();
        day.add(Calendar.DAY_OF_MONTH,1);
        return new long[]{start,day.getTimeInMillis()};
    }

    private static final class Key {
        final int channel;
        final long day;
        Key(int channel,long day){this.channel=channel;this.day=day;}
        @Override public int hashCode(){return 31*channel+Long.valueOf(day).hashCode();}
        @Override public boolean equals(Object other){
            if(!(other instanceof Key))return false;
            Key key=(Key)other;
            return channel==key.channel && day==key.day;
        }
    }

    static List<Programme> fetch(int channel,String utcDate) throws IOException {
        return fetch(channel,utcDate,FIRST_TIMEOUT_MS);
    }

    private static List<Programme> fetch(int channel,String utcDate,int timeoutMillis) throws IOException {
        if(!CHANNELS.containsValue(channel) || !utcDate.matches("[0-9]{8}"))throw new IOException("Unknown EPG request");
        long stop=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        URL url=new URL("https://epg.pw/api/epg.xml?channel_id="+channel+"&date="+utcDate);
        HttpsURLConnection connection=(HttpsURLConnection)url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(timeoutMillis);
        connection.setReadTimeout(timeoutMillis);
        connection.setRequestProperty("Accept","application/xml, text/xml");
        connection.setRequestProperty("Accept-Encoding","gzip");
        connection.setRequestProperty("Connection","close");
        AtomicBoolean expired=new AtomicBoolean();
        ScheduledFuture<?> cancel=DEADLINES.schedule(()->{
            expired.set(true);
            connection.disconnect();
        },Math.max(0,stop-System.nanoTime()),TimeUnit.NANOSECONDS);
        int status=0;
        ResponseBody body=null;
        try {
            status=connection.getResponseCode();
            if(status==HttpsURLConnection.HTTP_OK) {
                body=new ResponseBody(connection.getInputStream());
                return parseResponse(body,connection.getContentEncoding(),channel,stop,error->
                    error instanceof SocketTimeoutException?System.nanoTime()-stop>=0:expired.get());
            }
        } catch(PartialResponse partial) {
            throw partial;
        } catch(IOException unavailable) {
            int wireBytes=body==null?0:body.bytes;
            String stage=status!=HttpsURLConnection.HTTP_OK?"headers":wireBytes==0?"body_start":"body";
            throw new FetchFailure(status,stage,wireBytes,unavailable);
        } finally {
            cancel.cancel(false);
            connection.disconnect();
        }
        throw new FetchFailure(status,"headers",0,null);
    }

    private static final class Failure {
        final long retryAt;
        final int rounds;
        Failure(long now,int rounds){
            this.rounds=Math.min(rounds,EXTEND_COOLDOWN_AFTER);
            this.retryAt=now+(this.rounds==EXTEND_COOLDOWN_AFTER?EXTENDED_COOLDOWN_MS:FAILURE_COOLDOWN_MS);
        }
    }

    private static final class FetchFailure extends IOException {
        final int status,wireBytes;
        final String stage;
        FetchFailure(int status,String stage,int wireBytes,IOException cause){
            super(cause);
            this.status=status;
            this.stage=stage;
            this.wireBytes=wireBytes;
        }
    }

    static final class PartialResponse extends IOException {
        final List<Programme> rows;
        final int wireBytes;
        PartialResponse(List<Programme> rows,int wireBytes,IOException deadline){
            super("EPG read stopped at the network deadline",deadline);
            this.rows=rows;
            this.wireBytes=wireBytes;
        }
    }

    private static final class ResponseBody extends FilterInputStream {
        int bytes;
        ResponseBody(InputStream input){super(input);}

        @Override public int read() throws IOException {
            int value=in.read();
            if(value!=-1)count(1);
            return value;
        }

        @Override public int read(byte[] buffer,int offset,int size) throws IOException {
            int received=in.read(buffer,offset,Math.min(size,MAX_BYTES+1-bytes));
            if(received>0)count(received);
            return received;
        }

        private void count(int received) throws IOException {
            bytes+=received;
            if(bytes>MAX_BYTES)throw new IOException("EPG transfer exceeded byte limit");
        }
    }

    static List<Programme> parse(InputStream input,int channel) throws IOException {
        return readXml(input,channel,System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(RETRY_TIMEOUT_MS),true,error->false);
    }

    static List<Programme> parseResponse(InputStream input,String encoding,int channel,long stop) throws IOException {
        return parseResponse(input,encoding,channel,stop,error->false);
    }

    static List<Programme> parseResponse(InputStream input,String encoding,int channel,long stop,ReadDeadline deadline) throws IOException {
        ResponseBody wire=input instanceof ResponseBody?(ResponseBody)input:new ResponseBody(input);
        InputStream decoded=wire;
        try {
            boolean gzip="gzip".equalsIgnoreCase(encoding);
            if(gzip)decoded=new GZIPInputStream(wire);
            else if(encoding!=null && !encoding.isEmpty() && !"identity".equalsIgnoreCase(encoding))
                throw new IOException("Unsupported EPG content encoding");
            try {
                // A full gzip response must pass the inflater's trailer and checksum validation.
                return readXml(decoded,channel,stop,!gzip,deadline);
            } catch(PartialResponse partial) {
                throw new PartialResponse(partial.rows,wire.bytes,(IOException)partial.getCause());
            }
        } finally {
            try { decoded.close(); } catch(IOException ignored) { }
        }
    }

    private static List<Programme> readXml(InputStream input,int channel,long stop,boolean stopAtRoot,
            ReadDeadline deadline) throws IOException {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buffer=new byte[4096];
        int end=0;
        while(true){
            int count;
            try {
                count=input.read(buffer);
            } catch(SocketException | SocketTimeoutException interrupted) {
                if(data.size()==0 || Thread.currentThread().isInterrupted() || !deadline.reached(interrupted))throw interrupted;
                List<Programme> rows=parseXml(data.toByteArray(),channel,true);
                if(rows.isEmpty())throw interrupted;
                throw new PartialResponse(rows,0,interrupted);
            }
            if(count==-1)break;
            if(System.nanoTime()-stop>=0 || Thread.currentThread().isInterrupted())
                throw new SocketTimeoutException("EPG response deadline exceeded");
            if(data.size()+count>MAX_BYTES)throw new IOException("EPG XML exceeded byte limit");
            data.write(buffer,0,count);
            if(stopAtRoot){
                // A plain response may deliver the complete XML before its HTTP terminator.
                for(int i=0;i<count;i++){
                    byte value=buffer[i];
                    if(end==XMLTV_END.length() && (value==' ' || value=='\r' || value=='\n' || value=='\t'))continue;
                    if(end==XMLTV_END.length())end=0;
                    end=value==XMLTV_END.charAt(end)?end+1:value=='<'?1:0;
                }
                if(end==XMLTV_END.length())break;
            }
        }
        return parseXml(data.toByteArray(),channel,false);
    }

    private static List<Programme> parseXml(byte[] bytes,int channel,boolean partial) throws IOException {
        ByteBuffer encoded=ByteBuffer.wrap(bytes);
        String text;
        if(partial){
            CharBuffer decoded=CharBuffer.allocate(bytes.length);
            CoderResult result=StandardCharsets.UTF_8.newDecoder().decode(encoded,decoded,false);
            if(result.isError())result.throwException();
            decoded.flip();
            text=decoded.toString();
        } else text=StandardCharsets.UTF_8.newDecoder().decode(encoded).toString();
        if(text.startsWith("\ufeff"))text=text.substring(1);
        // XML declarations are case-sensitive. Scan the UTF-8 text before any parser sees it.
        if(text.contains("<!DOCTYPE") || text.contains("<!ENTITY"))throw new IOException("XMLTV DTDs are disabled");
        GuideHandler handler=new GuideHandler(channel);
        try {
            SAXParserFactory factory=SAXParserFactory.newInstance();
            factory.setNamespaceAware(false);
            XMLReader reader=factory.newSAXParser().getXMLReader();
            reader.setEntityResolver((publicId,systemId)->{throw new SAXException("XMLTV external entities are disabled");});
            reader.setContentHandler(handler);
            reader.setErrorHandler(handler);
            reader.parse(new InputSource(partial?new XmlPrefix(text):new StringReader(text)));
        } catch(XmlPrefixEnd end) {
            if(!partial)throw end;
        } catch(SAXException invalid) {
            if(!partial || !(invalid.getException() instanceof XmlPrefixEnd))
                throw new IOException("Invalid XMLTV response",invalid);
        } catch(ParserConfigurationException invalid) {
            throw new IOException("Invalid XMLTV response",invalid);
        }
        return Collections.unmodifiableList(new ArrayList<>(handler.programmes.values()));
    }

    private static final class XmlPrefix extends StringReader {
        XmlPrefix(String text){super(text);}

        @Override public int read() throws IOException {
            int received=super.read();
            if(received<0)throw new XmlPrefixEnd();
            return received;
        }

        @Override public int read(char[] buffer,int offset,int size) throws IOException {
            if(size==0)return 0;
            int received=super.read(buffer,offset,size);
            if(received<0)throw new XmlPrefixEnd();
            return received;
        }
    }

    private static final class XmlPrefixEnd extends IOException { }

    private static final class GuideHandler extends DefaultHandler {
        final TreeMap<Long,Programme> programmes=new TreeMap<>();
        private final String channel;
        private final SimpleDateFormat timestamp=new SimpleDateFormat("yyyyMMddHHmmss Z",Locale.ROOT);
        private int depth;
        private long start,end;
        private String title;
        private boolean russian, readingRussian;
        private StringBuilder reading;

        GuideHandler(int channel){
            this.channel=Integer.toString(channel);
            timestamp.setTimeZone(UTC);
            timestamp.setLenient(false);
        }

        @Override public void error(SAXParseException invalid) throws SAXException { throw invalid; }

        @Override public void startElement(String uri,String local,String name,Attributes attributes) throws SAXException {
            depth++;
            if(depth==1 && !name.equals("tv"))throw new SAXException("Expected XMLTV root");
            if(depth==2 && name.equals("programme")) {
                boolean known=channel.equals(attributes.getValue("channel"));
                start=known?time(attributes.getValue("start")):-1;
                end=known?time(attributes.getValue("stop")):-1;
                title=null;
                russian=false;
            } else if(depth==3 && name.equals("title") && start>=0 && end>start) {
                String language=attributes.getValue("lang");
                readingRussian="ru".equalsIgnoreCase(language) || "rus".equalsIgnoreCase(language);
                if(title==null || !russian && readingRussian)reading=new StringBuilder();
            }
        }

        @Override public void characters(char[] chars,int from,int length){
            if(reading!=null && reading.length()<256)reading.append(chars,from,Math.min(length,256-reading.length()));
        }

        @Override public void endElement(String uri,String local,String name) {
            if(depth==3 && name.equals("title") && reading!=null) {
                String candidate=reading.toString().trim().replaceAll("\\s+"," ");
                if(!candidate.isEmpty()){title=candidate;russian=readingRussian;}
                reading=null;
            } else if(depth==2) {
                if(name.equals("programme") && title!=null && end>start && !programmes.containsKey(start))
                    programmes.put(start,new Programme(title,start,end));
                start=end=-1;
            }
            depth--;
        }

        private long time(String value){
            if(value==null || !TIME.matcher(value).matches())return -1;
            ParsePosition position=new ParsePosition(0);
            Date parsed=timestamp.parse(value,position);
            return parsed!=null && position.getIndex()==value.length()?parsed.getTime():-1;
        }
    }
}
