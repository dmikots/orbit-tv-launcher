package tv.orbit.launcher;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.QRCodeWriter;
import java.net.URI;

public final class OrbitWelcomeTest {
    public static void main(String[] args) throws Exception {
        String mail = OrbitSupport.ideaEmail();
        URI target = new URI(mail);
        assert target.getScheme().equals("mailto");
        assert target.getRawSchemeSpecificPart().equals("orbitlauncher@agentmail.to?subject=Orbit%20TV%20feedback");
        String form="https://forms.yandex.ru/u/6b32ff321f1eb51fc2de910f/";
        assert OrbitSupport.ideaTarget().equals(form);
        assert decodesAfterScaling(OrbitSupport.ideaTarget()).equals(form);
        assert decodesAfterScaling(mail).equals(mail);


        System.out.println("OrbitWelcomeTest passed");
    }

    private static String decodesAfterScaling(String text) throws Exception {
        int source=512, displayed=248;
        BitMatrix qr=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,source,source);
        int[] pixels=new int[displayed*displayed];
        for(int y=0;y<displayed;y++)for(int x=0;x<displayed;x++)
            pixels[y*displayed+x]=qr.get(x*source/displayed,y*source/displayed)?0xff000000:0xffffffff;
        BinaryBitmap image=new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(displayed,displayed,pixels)));
        return new QRCodeReader().decode(image).getText();
    }
}
