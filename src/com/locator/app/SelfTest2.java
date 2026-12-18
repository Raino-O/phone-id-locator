package com.locator.app;
public class SelfTest2 {
    public static void main(String[] a) throws Exception {
        IdCard id = IdCard.load(new java.io.FileInputStream(a[1]));
        String[] ids = {"11010519491231002X","44030520000101003X","130102199502073313","440305200001010036"};
        for (String i : ids) {
            IdCard.Info n = id.parse(i);
            System.out.println("ID " + i + " -> valid=" + n.valid + " reg=" + n.region + " birth=" + n.birth + " gender=" + n.gender + " age=" + n.age + (n.valid?"":" err="+n.error));
        }
    }
}
