package tv.orbit.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Collections;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.GZIPOutputStream;

public final class LiveGuideTest {
    public static void main(String[] args) throws Exception {
        parsesOffsetsAndRejectsBadDates();
        readsCompleteXmlBeforeTransportCloses();
        boundsDecodedXmlSize();
        acceptsOnlyFinishedProgrammesAfterAReadDeadline();
        rejectsCorruptPartialData();
        publishesPartialThenKeepsTheRicherAnswer();
        requestsTheUnshiftedFederalSchedules();
        selectsCurrentAndFutureAcrossGaps();
        rejectsExternalEntitiesAndMalformedXml();
        publishesAChannelWithoutWaitingForOthers();
        readsPreviousDayWhenMidnightResponseIsEmpty();
        retriesOneTransientFailure();
        keepsFailureCooldownBetweenVisits();
        backsOffRepeatedFailuresAndRecovers();
        filtersByTheRequestedLocalDay();
        waitsForAllPartsOfLocalDay();
        keepsCachedScheduleBetweenVisits();
        System.out.println("LiveGuideTest passed");
    }

    private static void parsesOffsetsAndRejectsBadDates() throws IOException {
        List<LiveGuide.Programme> programmes=LiveGuide.parse(xml(
            item("5903","20261230020000 +0300","20261230040000 +0300","Ночной выпуск")
            +item("5903","20261229080100 -0500","20261229083200 -0500","Дневной выпуск")
            +item("5903","20260229120000 +0000","20260229140000 +0000","Невозможная дата")
            +item("5903","20261229120000","20261229140000 +0000","Без часового пояса")
            +item("5903","20261229120000 +0060","20261229140000 +0000","Неверное смещение")
            +item("5903","20261229120000 +0000","20261229110000 +0000","Обратный интервал")
            +item("5960","20261229160000 +0000","20261229170000 +0000","Другой канал")),5903);
        assert programmes.size()==2;
        assert programmes.get(0).startMillis==1798549260000L;
        assert programmes.get(1).startMillis==1798585200000L;
        assert programmes.get(1).endMillis==1798592400000L;
    }

    private static void requestsTheUnshiftedFederalSchedules() throws Exception {
        CountDownLatch updates=new CountDownLatch(2);
        long now=1798549860000L;
        try(LiveGuide guide=new LiveGuide(Runnable::run,updates::countDown,()->now,(channel,date,timeout)->
            LiveGuide.parse(xml(item(Integer.toString(channel),"20261229131000 +0000",
                "20261229150000 +0000",Integer.toString(channel))),channel))) {
            assert guide.supported("НТВ");
            assert guide.supported("Россия 1");
            guide.request("НТВ");
            guide.request("Россия 1");
            assert updates.await(2,TimeUnit.SECONDS);
            assert guide.current("НТВ",now).now.title.equals("5926");
            assert guide.current("Россия 1",now).now.title.equals("6091");
        }
    }

    private static void readsCompleteXmlBeforeTransportCloses() throws Exception {
        String text="<tv>"+item("5903","20261229131000 +0000","20261229150000 +0000","События")+"</tv>\n";
        InputStream input=new InputStream() {
            final ByteArrayInputStream xml=bytes(text);
            @Override public int read() throws IOException {
                int next=xml.read();
                if(next<0)throw new SocketTimeoutException("HTTP terminator stalled");
                return next;
            }
            @Override public int read(byte[] buffer,int offset,int length) throws IOException {
                int read=xml.read(buffer,offset,Math.min(length,3));
                if(read<0)throw new SocketTimeoutException("HTTP terminator stalled");
                return read;
            }
        };
        List<LiveGuide.Programme> found=LiveGuide.parse(input,5903);
        assert found.size()==1 && found.get(0).title.equals("События");
    }

    private static void boundsDecodedXmlSize() throws Exception {
        byte[] oversized=new byte[512*1024+1];
        Arrays.fill(oversized,(byte)' ');
        try {
            LiveGuide.parseResponse(new ByteArrayInputStream(gzip(oversized)),"gzip",5903,System.nanoTime()+TimeUnit.SECONDS.toNanos(2));
            throw new AssertionError("Oversized decoded XMLTV was accepted");
        } catch(IOException expected) { }
        String text="<tv>"+item("5903","20261229131000 +0000","20261229150000 +0000","События")+"</tv>";
        List<LiveGuide.Programme> found=LiveGuide.parseResponse(
            new ByteArrayInputStream(gzip(text.getBytes(StandardCharsets.UTF_8))),"gzip",5903,System.nanoTime()+TimeUnit.SECONDS.toNanos(2));
        assert found.size()==1 && found.get(0).title.equals("События");
    }

    private static byte[] gzip(byte[] bytes) throws IOException {
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        try(GZIPOutputStream gzip=new GZIPOutputStream(result)){gzip.write(bytes);}
        return result.toByteArray();
    }

    private static void acceptsOnlyFinishedProgrammesAfterAReadDeadline() throws Exception {
        String first=item("5903","20261229131000 +0000","20261229134000 +0000","Полученная передача");
        String last=item("5903","20261229134000 +0000","20261229150000 +0000","Оборванная передача");
        byte[] prefix=("<tv>"+first+last.substring(0,last.length()-7)).getBytes(StandardCharsets.UTF_8);
        for(String encoding:new String[]{"identity","gzip"}) {
            byte[] transport=prefix;
            if(encoding.equals("gzip")) {
                byte[] compressed=gzip(prefix);
                transport=Arrays.copyOf(compressed,compressed.length-8);
            }
            try {
                LiveGuide.parseResponse(stalled(transport),encoding,5903,futureDeadline(),error->error instanceof SocketTimeoutException);
                throw new AssertionError("A transport prefix was treated as a full response");
            } catch(LiveGuide.PartialResponse received) {
                assert received.rows.size()==1;
                assert received.rows.get(0).title.equals("Полученная передача");
            }
        }
        rejectsPartial(new ByteArrayInputStream(prefix),"identity",error->error instanceof SocketTimeoutException);
        rejectsPartial(stalled(prefix),"identity",error->false);
    }

    private static void rejectsCorruptPartialData() throws Exception {
        String body="<tv>"+item("5903","20261229131000 +0000","20261229150000 +0000","Передача");
        rejectsPartial(stalled((body+"</other>").getBytes(StandardCharsets.UTF_8)),"identity",error->true);
        rejectsPartial(stalled(("<!DOCTYPE tv>"+body).getBytes(StandardCharsets.UTF_8)),"identity",error->true);
        byte[] prefix=(body+"<programme>").getBytes(StandardCharsets.UTF_8);
        byte[] invalidUtf8=Arrays.copyOf(prefix,prefix.length+1);
        invalidUtf8[prefix.length]=(byte)0xff;
        rejectsPartial(stalled(invalidUtf8),"identity",error->true);
        byte[] corrupt=gzip((body+"</tv>").getBytes(StandardCharsets.UTF_8));
        corrupt[corrupt.length-8]^=1;
        rejectsPartial(stalled(corrupt),"gzip",error->true);
    }

    private static void rejectsPartial(InputStream input,String encoding,LiveGuide.ReadDeadline deadline) throws Exception {
        try {
            LiveGuide.parseResponse(input,encoding,5903,futureDeadline(),deadline);
            throw new AssertionError("Invalid transport accepted as a full response");
        } catch(LiveGuide.PartialResponse invalid) {
            throw new AssertionError("Invalid transport accepted as a partial response",invalid);
        } catch(IOException expected) { }
    }

    private static void publishesPartialThenKeepsTheRicherAnswer() throws Exception {
        AtomicInteger attempts=new AtomicInteger();
        AtomicLong now=new AtomicLong(1798549860000L);
        LinkedBlockingQueue<Boolean> changes=new LinkedBlockingQueue<>();
        LiveGuide.DailyCache retained=new LiveGuide.DailyCache();
        String current=item("5903","20261229131000 +0000","20261229134000 +0000","Сейчас");
        String next=item("5903","20261229134000 +0000","20261229141000 +0000","Далее");
        String complete=item("5903","20261229131000 +0000","20261229141000 +0000","Полный ответ");
        try(LiveGuide guide=new LiveGuide(Runnable::run,()->changes.add(true),now::get,(ch,day,timeout)->{
            int attempt=attempts.incrementAndGet();
            if(attempt==1)throw new LiveGuide.PartialResponse(LiveGuide.parse(xml(current+next),ch),100,new SocketTimeoutException());
            throw new LiveGuide.PartialResponse(LiveGuide.parse(xml(current),ch),80,new SocketTimeoutException());
        },retained)) {
            guide.request("Россия 1 (+1)");
            assert changes.poll(800,TimeUnit.MILLISECONDS)!=null;
            assert attempts.get()==1;
            assert guide.day("Россия 1 (+1)",now.get()).size()==2;
            assert changes.poll(3,TimeUnit.SECONDS)!=null;
            assert guide.day("Россия 1 (+1)",now.get()).size()==2;
        }
        try(LiveGuide reopened=new LiveGuide(Runnable::run,()->changes.add(true),now::get,(ch,day,timeout)->
                LiveGuide.parse(xml(complete),ch),retained)) {
            assert reopened.day("Россия 1 (+1)",now.get()).size()==2;
            reopened.request("Россия 1 (+1)");
            assert changes.poll(150,TimeUnit.MILLISECONDS)==null;
            now.addAndGet(45_000L);
            reopened.request("Россия 1 (+1)");
            assert changes.poll(2,TimeUnit.SECONDS)!=null;
            assert reopened.current("Россия 1 (+1)",now.get()).now.title.equals("Полный ответ");
        }
        try(LiveGuide reopened=new LiveGuide(Runnable::run,()->{},now::get,(ch,day,timeout)->{
            throw new AssertionError("A full result should replace the provisional cache");
        },retained)) {
            assert reopened.day("Россия 1 (+1)",now.get()).size()==1;
            assert reopened.current("Россия 1 (+1)",now.get()).now.title.equals("Полный ответ");
        }
    }

    private static InputStream stalled(byte[] contents) {
        return new InputStream() {
            final ByteArrayInputStream data=new ByteArrayInputStream(contents);
            @Override public int read() throws IOException {
                int next=data.read();
                if(next<0)throw new SocketTimeoutException("Response body deadline");
                return next;
            }
            @Override public int read(byte[] buffer,int offset,int size) throws IOException {
                if(size==0)return 0;
                int count=data.read(buffer,offset,size);
                if(count<0)throw new SocketTimeoutException("Response body deadline");
                return count;
            }
        };
    }

    private static long futureDeadline(){return System.nanoTime()+TimeUnit.SECONDS.toNanos(2);}

    private static void selectsCurrentAndFutureAcrossGaps() throws IOException {
        List<LiveGuide.Programme> rows=LiveGuide.parse(xml(
            item("5903","20261229220000 +0000","20261229223000 +0000","Первый")
            +item("5903","20261229234500 +0000","20261230002000 +0000","Через полночь")
            +item("5903","20261229234500 +0000","20261230002000 +0000","Через полночь")
            +item("5903","20261230003000 +0000","20261230010000 +0000","Третий")),5903);
        assert rows.size()==3;
        LiveGuide.NowNext gap=LiveGuide.select(rows,rows.get(0).endMillis);
        assert gap.now==null && gap.next.title.equals("Через полночь");
        LiveGuide.NowNext midnight=LiveGuide.select(rows,1798588800000L);
        assert midnight.now.title.equals("Через полночь") && midnight.next.title.equals("Третий");
        assert LiveGuide.select(rows,rows.get(2).endMillis).now==null;
        assert LiveGuide.select(rows,rows.get(2).endMillis).next==null;
    }

    private static void rejectsExternalEntitiesAndMalformedXml() throws IOException {
        rejects("<!DOCTYPE tv [<!ENTITY probe SYSTEM 'file:///unavailable'>]><tv>&probe;</tv>");
        rejects("<tv><programme");
        rejects("<other/>");
    }

    private static void rejects(String text) throws IOException {
        try {
            LiveGuide.parse(bytes(text),5903);
            throw new AssertionError("Invalid XMLTV accepted");
        } catch(IOException expected) { }
    }

    private static void publishesAChannelWithoutWaitingForOthers() throws Exception {
        AtomicInteger requests=new AtomicInteger();
        CountDownLatch waiting=new CountDownLatch(1);
        CountDownLatch release=new CountDownLatch(1);
        CountDownLatch update=new CountDownLatch(1);
        long now=1798549860000L;
        try(LiveGuide guide=new LiveGuide(Runnable::run,update::countDown,()->now,(channel,day,timeout)->{
            requests.incrementAndGet();
            assert day.equals("20261229");
            if(channel==5960) {
                waiting.countDown();
                try { release.await(3,TimeUnit.SECONDS); }
                catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            }
            return LiveGuide.parse(xml(item(Integer.toString(channel),"20261229131000 +0000",
                "20261229150000 +0000","События")
                +item(Integer.toString(channel),"20261230010000 +0000","20261230020000 +0000","Следующие сутки")),channel);
        })) {
            guide.request("Кастомный");
            assert guide.current("Кастомный",now).now==null;
            guide.request("Россия 24");
            assert waiting.await(2,TimeUnit.SECONDS);
            guide.request("Россия 1 (+1)");
            guide.request("Россия 1 (+1)");
            assert update.await(2,TimeUnit.SECONDS);
            assert guide.current("Россия 1 (+1)",now).now.title.equals("События");
            assert guide.current("Россия 24",now).now==null;
            assert guide.day("Россия 1 (+1)",now).size()==1;
            guide.request("Россия 1 (+1)");
            assert requests.get()==2;
        } finally {
            release.countDown();
        }
    }

    private static void readsPreviousDayWhenMidnightResponseIsEmpty() throws Exception {
        CountDownLatch both=new CountDownLatch(2);
        long afterMidnight=1798588800000L+30*60_000L;
        try(LiveGuide guide=new LiveGuide(Runnable::run,both::countDown,()->afterMidnight,(channel,date,timeout)->{
            if(date.equals("20261230"))return Collections.emptyList();
            assert date.equals("20261229");
            return LiveGuide.parse(xml(item("5903","20261229233000 +0000",
                "20261230010000 +0000","Ночной выпуск")),channel);
        })) {
            guide.request("Россия 1 (+1)");
            assert both.await(2,TimeUnit.SECONDS) : "Previous UTC day was not requested";
            assert guide.current("Россия 1 (+1)",afterMidnight).now.title.equals("Ночной выпуск");
        }
    }

    private static void retriesOneTransientFailure() throws Exception {
        AtomicInteger attempts=new AtomicInteger();
        CountDownLatch first=new CountDownLatch(1), updated=new CountDownLatch(1);
        long now=1798549860000L;
        try(LiveGuide guide=new LiveGuide(Runnable::run,updated::countDown,()->now,(channel,date,timeout)->{
            if(attempts.incrementAndGet()==1) {
                assert timeout==3500;
                first.countDown();
                throw new SocketTimeoutException("request text must never be logged");
            }
            assert timeout==6000;
            return LiveGuide.parse(xml(item("6091","20261229131000 +0000",
                "20261229150000 +0000","События")),channel);
        })) {
            assert !guide.loading("Россия 1",now,TimeZone.getTimeZone("UTC"));
            assert !guide.loading("Неизвестный канал",now,TimeZone.getTimeZone("UTC"));
            guide.request("Россия 1");
            assert first.await(2,TimeUnit.SECONDS);
            assert guide.loading("Россия 1",now,TimeZone.getTimeZone("UTC"));
            for(int i=0;i<10;i++)guide.request("Россия 1");
            assert updated.await(4,TimeUnit.SECONDS);
            assert attempts.get()==2;
            assert !guide.loading("Россия 1",now,TimeZone.getTimeZone("UTC"));
            assert guide.current("Россия 1",now).now.title.equals("События");
        }
    }

    private static void keepsFailureCooldownBetweenVisits() throws Exception {
        AtomicInteger attempts=new AtomicInteger();
        AtomicLong now=new AtomicLong(1798549860000L);
        CountDownLatch unavailable=new CountDownLatch(1), recovered=new CountDownLatch(1);
        LiveGuide.DailyCache retained=new LiveGuide.DailyCache();
        try(LiveGuide first=new LiveGuide(Runnable::run,unavailable::countDown,now::get,(channel,date,timeout)->{
            attempts.incrementAndGet();
            throw new SocketTimeoutException();
        },retained)) {
            first.request("Россия 1");
            assert unavailable.await(4,TimeUnit.SECONDS);
            assert attempts.get()==2;
        }
        try(LiveGuide reopened=new LiveGuide(Runnable::run,recovered::countDown,now::get,(channel,date,timeout)->{
            attempts.incrementAndGet();
            return LiveGuide.parse(xml(item("6091","20261229131000 +0000",
                "20261229150000 +0000","События")),channel);
        },retained)) {
            reopened.request("Россия 1");
            assert !recovered.await(150,TimeUnit.MILLISECONDS);
            assert attempts.get()==2;
            now.addAndGet(45_000L);
            reopened.request("Россия 1");
            assert recovered.await(2,TimeUnit.SECONDS);
            assert attempts.get()==3;
        }
    }

    private static void backsOffRepeatedFailuresAndRecovers() throws Exception {
        AtomicInteger attempts=new AtomicInteger();
        AtomicLong now=new AtomicLong(1798549860000L);
        LinkedBlockingQueue<Boolean> completed=new LinkedBlockingQueue<>();
        try(LiveGuide guide=new LiveGuide(Runnable::run,()->completed.add(true),now::get,(channel,day,timeout)->{
            if(attempts.incrementAndGet()<=6)throw new SocketTimeoutException();
            return LiveGuide.parse(xml(item("6091","20261229131000 +0000",
                "20261229150000 +0000","События")),channel);
        })) {
            for(int round=0;round<3;round++) {
                guide.request("Россия 1");
                assert completed.poll(3,TimeUnit.SECONDS)!=null;
                now.addAndGet(45_000L);
            }
            guide.request("Россия 1");
            assert completed.poll(150,TimeUnit.MILLISECONDS)==null;
            assert attempts.get()==6;
            now.addAndGet(255_000L);
            guide.request("Россия 1");
            assert completed.poll(2,TimeUnit.SECONDS)!=null;
            assert attempts.get()==7;
            assert guide.current("Россия 1",now.get()).now.title.equals("События");
        }
    }

    private static void filtersByTheRequestedLocalDay() throws Exception {
        CountDownLatch both=new CountDownLatch(2);
        long now=1798549860000L;
        TimeZone moscow=TimeZone.getTimeZone("Europe/Moscow");
        String title="Россия 1 (+1)";
        try(LiveGuide guide=new LiveGuide(Runnable::run,both::countDown,()->now,(channel,date,timeout)->{
            String programme=date.equals("20261228")
                ?item("5903","20261228223000 +0000","20261228230000 +0000","01:30 в Москве")
                :item("5903","20261229220000 +0000","20261229230000 +0000","Завтра в Москве");
            return LiveGuide.parse(xml(programme),channel);
        })) {
            guide.requestDay(title,now,moscow);
            assert both.await(2,TimeUnit.SECONDS);
            assert guide.day(title,now).get(0).title.equals("Завтра в Москве");
            assert guide.day(title,now,moscow).size()==1;
            assert guide.day(title,now,moscow).get(0).title.equals("01:30 в Москве");
        }
    }

    private static void waitsForAllPartsOfLocalDay() throws Exception {
        CountDownLatch first=new CountDownLatch(1), done=new CountDownLatch(2), release=new CountDownLatch(1);
        long now=1798549860000L;
        TimeZone moscow=TimeZone.getTimeZone("Europe/Moscow");
        String title="Россия 1 (+1)";
        try(LiveGuide guide=new LiveGuide(Runnable::run,()->{first.countDown();done.countDown();},()->now,
                (channel,date,timeout)->{
            if(date.equals("20261228")) {
                try { assert release.await(3,TimeUnit.SECONDS); }
                catch(InterruptedException stopped){Thread.currentThread().interrupt();throw new java.io.IOException(stopped);}
            }
            return LiveGuide.parse(xml(item("5903",date+"223000 +0000",date+"230000 +0000","Передача")),channel);
        })) {
            guide.requestDay(title,now,moscow);
            assert first.await(2,TimeUnit.SECONDS);
            assert !guide.loading(title,now,TimeZone.getTimeZone("UTC"));
            assert guide.loading(title,now,moscow);
            release.countDown();
            assert done.await(2,TimeUnit.SECONDS);
            assert !guide.loading(title,now,moscow);
        } finally {release.countDown();}
    }

    private static void keepsCachedScheduleBetweenVisits() throws Exception {
        CountDownLatch update=new CountDownLatch(1);
        LiveGuide.DailyCache retained=new LiveGuide.DailyCache();
        long now=1798549860000L;
        String title="Россия 1 (+1)";
        try(LiveGuide first=new LiveGuide(Runnable::run,update::countDown,()->now,(channel,date,timeout)->
            LiveGuide.parse(xml(item("5903","20261229131000 +0000",
                "20261229150000 +0000","События")),channel),retained)) {
            first.request(title);
            assert update.await(2,TimeUnit.SECONDS);
        }
        try(LiveGuide reopened=new LiveGuide(Runnable::run,()->{},()->now,(channel,date,timeout)->{
            throw new AssertionError("A repeat visit should read the per-day cache");
        },retained)) {
            reopened.request(title);
            assert reopened.current(title,now).now.title.equals("События");
        }
    }

    private static ByteArrayInputStream xml(String body){return bytes("<tv>"+body+"</tv>");}
    private static ByteArrayInputStream bytes(String value){
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }
    private static String item(String channel,String start,String stop,String name){
        return "<programme channel='"+channel+"' start='"+start+"' stop='"+stop+"'><title>"+
            name+"</title></programme>";
    }
}
