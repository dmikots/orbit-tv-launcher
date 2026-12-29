package tv.orbit.launcher;

public final class SearchNavigationTest {
    public static void main(String[] args) {
        SearchScreen.Navigation n=new SearchScreen.Navigation();
        check(n.keyboard==0);
        for(int i=0;i<3;i++) n.move(0,1,0);
        for(int i=0;i<4;i++) n.move(1,0,0);
        check(SearchScreen.RU.charAt(n.keyboard)=='Х');
        n.move(0,-1,0);n.move(-1,0,0);
        check(SearchScreen.RU.charAt(n.keyboard)=='О');
        for(int i=0;i<3;i++) n.move(1,0,3);
        check(n.result==0);
        n.result=-1;n.keyboard=17;n.move(1,0,0);check(n.keyboard==17);
        n.keyboard=0;n.move(0,-1,0);check(n.keyboard>=SearchScreen.CONTROLS);
        n.move(0,1,0);check(n.keyboard<6);
        n.limit=SearchScreen.DIGITS.length();n.keyboard=0;
        n.move(0,1,0);
        for(int i=0;i<3;i++) n.move(1,0,0);
        check(n.keyboard==9);
        n.keyboard=SearchScreen.CONTROLS+3;n.move(1,0,9);check(n.result==0);
        n.move(0,1,9);n.move(0,1,9);n.move(0,1,9);n.move(0,1,9);
        check(n.result==8);
        n.move(-1,0,9);check(n.result==-1);
        check(SearchScreen.RU.length()==33 && SearchScreen.EN.length()==26);
        System.out.println("Search navigation OK");
    }
    static void check(boolean value) {if(!value) throw new AssertionError();}
}
