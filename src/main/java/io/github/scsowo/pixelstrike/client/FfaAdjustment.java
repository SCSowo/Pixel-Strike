package io.github.scsowo.pixelstrike.client;

import java.util.Locale;

/** Display units only. Server values are never inferred from a coloured bar. */
record FfaAdjustment(String value,String change,double original,double adjusted) {
    static FfaAdjustment compare(double from,double to,double scale,boolean multiplier) {
        String result=number(to,multiplier);
        // Older servers send final head damage without the unadjusted value.
        if(!Double.isFinite(from) || from<0) from=to;
        double denominator=Math.max(scale,Math.max(from,to));
        String source=number(from,multiplier);
        if(source.equals(result))
            return new FfaAdjustment(result,"",to/denominator,to/denominator);
        String sign=to>from?"+":"-";
        double percent=from==0?0:Math.abs(to-from)*100/from;
        String delta=from==0?sign+number(to,false):sign+(percent<.05?"<0.1":number(percent,false))+"%";
        return new FfaAdjustment(source+" → "+result,delta,from/denominator,to/denominator);
    }

    private static String number(double n,boolean multiplier) {
        String format=n>=10000?"%.2g":multiplier?"%.2f":"%.1f";
        return (multiplier?"x":"")+String.format(Locale.ROOT,format,n);
    }

    int start(int width) {return (int)Math.round(Math.min(original,adjusted)*width);}
    int end(int width) {return (int)Math.round(Math.max(original,adjusted)*width);}
}
