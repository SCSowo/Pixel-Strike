"""Render Pixel Strike's original C4 samples with NumPy, SciPy and soundfile >= 0.13."""
from pathlib import Path
import numpy as np
from scipy import signal
import soundfile as sf

HZ = 48000
OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/pixelstrike/sounds/c4'
rng = np.random.default_rng(513)
D = 1174.659  # D6


def time(seconds):
    return np.arange(round(seconds * HZ)) / HZ


def put(dst, offset, sound):
    i = round(HZ * offset)
    stop = min(len(dst), i + len(sound))
    dst[i:stop] += sound[:stop-i]


def tone(t, freq):
    return np.sin(2*np.pi * np.cumsum(np.broadcast_to(freq, t.shape)) / HZ)


def noise(t, lo, hi):
    sos = signal.butter(3, (lo, hi), 'bandpass', fs=HZ, output='sos')
    n = signal.sosfilt(sos, rng.normal(size=len(t)))
    return n / n.std()


def env(t, rise, fall):
    return np.minimum(1, t / rise) * np.exp(-t / fall)


def tap(f, length, metal=0):
    # Impulsive wood/stone body and a separate, slightly inharmonic metal tine.
    t = time(length)
    wood = tone(t, f*(1+.35*np.exp(-t/.003))) + .45*tone(t, f*1.53)
    edge = .27*noise(t, 900, 11800) + .18*tone(t, f*4.19)
    ring = .54*tone(t, 1933) + .34*tone(t, 3150) + .18*tone(t, 5431)
    return (wood*env(t, .0007, length/6) + edge*env(t, .0003, .004)
            + metal*ring*env(t, .0005, length/4))


def note(f, length, sustain=.48):
    # The body ticks like a note block. Decaying chimes outline the electronic pitch.
    t = time(length)
    a = env(t, .0016, length*sustain) * np.minimum(1, (length-t)/.009)
    body = tone(t, f) + .58*tone(t, 2.003*f) + .14*tone(t, f*3)
    chime = .31*tone(t, 3.99*f) + .23*tone(t, f*2.78) + .1*noise(t, 2100, 6400)
    return a * (body + chime*np.exp(-t/.014))


def save(name, sound, peak):
    # Keep the transients intact. Reserve headroom for Vorbis reconstruction.
    sound = signal.sosfilt(signal.butter(2, 29, 'highpass', fs=HZ, output='sos'), sound)
    sound[-240:] *= np.cos(np.linspace(0, np.pi/2, 240))**2
    sound *= 10**(peak/20) / abs(signal.resample_poly(sound, 4, 1)).max()
    path = OUT / (name+'.ogg')
    sf.write(path, sound, HZ, subtype='VORBIS', compression_level=.06)
    decoded, rate = sf.read(path)
    assert rate == HZ and decoded.shape == sound.shape
    true_peak = abs(signal.resample_poly(decoded, 4, 1)).max()
    assert true_peak < .94, name
    print(f"{name:10} {len(sound)/HZ:5.3f}s   peak {20*np.log10(true_peak):5.1f} dBTP")


def chip(f, length):
    # Crushed stone and button contacts. Rough edges precede the short cavity resonance.
    t = time(length)
    ring = tone(t, f*(1+.07*noise(t, 48, 270))) + .32*tone(t, 2.382*f)
    return (.74*noise(t, 560, 6400)*env(t, .00022, length*.072)
            + .63*noise(t, 212, 1813)*env(t, .00042, length*.12)
            + .56*ring*env(t, .0004, length*.19))


def controls():
    start = np.zeros_like(time(.52))
    put(start, 0, .79*chip(254, .125))
    put(start, .022, .54*chip(619, .066))
    put(start, .057, .65*tap(163, .135, .56))
    put(start, .143, .47*note(D, .094))
    put(start, .235, .43*note(D*1.5, .135))
    save('plant', start, -4.2)

    key = chip(592, .096)
    put(key, .006, .84*tap(311, .073, .28))
    put(key, .004, .31*note(D*.75, .039))
    click = np.zeros_like(time(.24))
    put(click, 0, key)
    put(click, .138, .63*chip(864, .051))
    save('key', click, -3)

    latch = tap(143, .305, .16)
    put(latch, 0, .62*chip(205, .19))
    put(latch, .012, .74*tap(340, .092, .64))
    put(latch, .043, .4*tap(536, .11))
    put(latch, .054, .42*note(D*.5, .238))
    save('armed', latch, -4)

    tool = np.zeros_like(time(.31))
    for offset, f, volume in [(0, 490, 1), (.072, 705, .82), (.166, 421, 1.05)]:
        put(tool, offset, volume*.72*chip(f, .102))
        put(tool, offset+.003, volume*.71*tap(f, .093, .85))
        put(tool, offset+.007, .48*note(f*2, .09))
    save('tap', tool, -1.8)

    done = np.zeros_like(time(.64))
    put(done, 0, tap(340, .103, .34))
    put(done, .025, .44*note(D*.75, .235))
    put(done, .126, .55*note(D, .335))
    put(done, .197, .33*note(D*1.5, .44, .25))
    save('disarmed', done, -4.8)


def fuse():
    peak = -8.9
    tick = note(D, .124, 1.35)
    put(tick, 0, .35*tap(522, .047))
    save('tick', tick, peak)

    def short_tick(duration):
        # Reuse the original attack. Only the fading ring varies between taps.
        t = time(duration)
        ring = .02*noise(t, 2100, 6400)*env(np.maximum(t-.012, 0), .006, .016)
        return (tick[:len(t)] + ring) * np.minimum(1, (duration-t)/.009)

    # Keep 121 ms of noise draws so the latch and blasts stay reproducible.
    # The last single beep has only 100 ms before the latch. Leave 18 ms clear.
    urgent = short_tick(.121)
    save('urgent', urgent[:round(.082*HZ)], peak)

    t = time(1)
    f = 1120 + 335*(1-np.exp(-np.maximum(0, t-.046)/.092))
    wind = .29*tone(t, f) + .72*tone(t, f*2.003) + .09*tone(t, f*3.008)
    wind += .13*tone(t, f*1.005)
    sweep = wind*env(np.maximum(0, t-.046), .065, .19)
    put(sweep, 0, .53*chip(233, .147))
    put(sweep, .004, .53*tap(207, .115, .7))
    put(sweep, .012, .55*tap(618, .095, .78))
    save('final', sweep, -3.5)

    alarm = np.zeros_like(t)
    for i in range(12):
        put(alarm, i*.0875, short_tick(.045))
    save('alarm', alarm, peak)


def blast(far):
    # Stagger several low impacts. The distant layer has no sharp attack or close debris.
    t = time(4.8)
    y = np.zeros_like(t)
    for i, at in enumerate((0, .036, .094, .21, .34, .57, .91, 1.36)):
        q = time(2.9)
        layer = noise(q, 43, 154) + .48*noise(q, 130, 292)
        boom = tone(q, 52 + 81*np.exp(-q/.052)) * np.exp(-q/.29)
        cloud = layer*env(q, .042 if far else .006, .65) + .98*boom*env(q, .006, .34)
        put(y, at, cloud*(1 if i==0 else .65)*np.exp(-at/1.1))
    y += noise(t, 32, 89)*env(t, .2, 1.35)
    y += .6*noise(t, 180, 630)*env(t, .016, .71)
    if not far:
        y += 1.25*noise(t, 290, 2700)*env(t, .0013, .225)
        y += 1.27*noise(t, 2600, 11300)*env(t, .0005, .06)
        for offset in rng.uniform(.06, 2.1, 86):
            put(y, offset, rng.uniform(.28, .87)*np.exp(-offset/.78)
                * chip(rng.uniform(138, 525), rng.uniform(.039, .106)))
        y += .47*noise(t, 780, 4200)*env(t, .055, .68)
    y += (1+.15*noise(t, 4, 14)) * .86*noise(t, 49, 109)*env(t, .58, 1.93)
    y *= np.minimum(1, (4.8-t)/1.2)
    save('distant' if far else 'blast', y, -3 if far else -1.7)


if __name__ == '__main__':
    OUT.mkdir(parents=True, exist_ok=True)
    controls()
    fuse()
    blast(False)
    blast(True)
