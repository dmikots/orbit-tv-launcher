package tv.orbit.launcher;
public class MotionTest {
    public static void main(String[] args) {
        for(boolean strong:new boolean[]{false,true}) {
            float last=0;
            for(int t=0;t<=100000;t+=50) {
                float z=Drift.zoom(t,strong), x=Drift.pan(t,strong);
                assert Math.abs(x)<(z-1)*0.5f && z<1.10f;
                if(t>0) assert Math.abs(x-last)<0.001f;
                last=x;
            }
            assert Math.abs(Drift.pan(6000,strong))>.002;
        }
        assert Remote.action(3,false)==Remote.SYSTEM;
        assert Remote.action(183,false)==Remote.COLOR;
        assert Remote.action(183,true)==Remote.SYSTEM;
        System.out.println("Motion and keys OK");
    }
}
