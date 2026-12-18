package com.locator.app;

import java.io.FileInputStream;

public class SelfTest {
    public static void main(String[] args) throws Exception {
        PhoneDat pd = PhoneDat.load(new FileInputStream(args[0]));
        String[] tels = {"13800138000","13900000000","18800000000","13500000000","13666666666","19100000000"};
        for (String t : tels) {
            PhoneDat.Result r = pd.look(t);
            System.out.println("TEL " + t + " -> " + (r==null?"<none>":r.province+"|"+r.city+"|"+r.carrier+"|zip="+r.zip+"|ac="+r.areaCode));
        }
        IdCard id = IdCard.load(new FileInputStream(args[1]));
        String[] ids = {
            "11010519491231002X",
            "440305200001010034",
            "130102199502073317",  // 石家庄长安 男
            "110101199003077711",  // 北京东城 男
            "123456789012345678"   // 非法
        };
        // precompute check digit for 44030520000101003* and 13010219950207331*
        for (String i : ids) {
            IdCard.Info n = id.parse(i);
            System.out.println("ID " + i + " -> valid=" + n.valid + " reg=" + n.region + " birth=" + n.birth + " gender=" + n.gender + " age=" + n.age + (n.valid?"":" err="+n.error));
        }
        // compute check code for generated ids
        int[] W = {7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
        String CHK = "10X98765432";
        for (String p : new String[]{"44030520000101003","13010219950207331"}) {
            int s=0; for(int k=0;k<17;k++) s += (p.charAt(k)-'0')*W[k];
            System.out.println("prefix " + p + " check=" + CHK.charAt(s%11));
        }
    }
}
