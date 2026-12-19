package io.github.scsowo.pixelstrike.client;

/** Five columns per digit, one separator column. Each texel belongs to exactly one color. */
final class TimerFace {
    private static final int[][] DIGITS={
        {14,17,17,17,17,17,14}, {4,12,4,4,4,4,14},
        {14,17,1,2,4,8,31}, {30,1,1,14,1,1,30},
        {2,6,10,18,31,2,2}, {31,16,16,30,1,1,30},
        {14,16,16,30,17,17,14}, {31,1,2,4,8,8,8},
        {14,17,17,14,17,17,14}, {14,17,17,15,1,1,14}
    };
    static int width(String digits) { return digits.length()*6+1; }
    static boolean lit(String digits,int x,int y) {
        if(y<1 || y>7 || x<1 || x>=width(digits)-1 || x%6==0) return false;
        int digit=digits.charAt((x-1)/6)-'0';
        return (DIGITS[digit][y-1] & (1<<(5-x%6)))!=0;
    }
}
