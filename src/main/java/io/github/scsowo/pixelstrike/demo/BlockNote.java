package io.github.scsowo.pixelstrike.demo;

/** One frame-timed note. Key 12 is the unshifted vanilla sample. */
public record BlockNote(int millis,Voice voice,int key,float gain) {
    public enum Voice { HARP, PLING, BASS, FLUTE, KICK, SNARE, HAT, BIT, GUITAR, BELL }
    public BlockNote {
        if(voice==null || millis<0 || key<0 || key>24 || !(gain>0 && gain<=1)) throw new IllegalArgumentException("Invalid note");
    }
    public float pitch() { return (float)Math.pow(2,(key-12)/12.0); }
}
