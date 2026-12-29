"""Encore, based on Metrolist. Licensed under GPL-3.0.

Listens to one song and writes timed Bangla lyrics. Nothing leaves the PC.
usage: writer.py AUDIO OUT.json      The last line printed says what happened.
exit codes: 0 written, 3 not Bangla or no singing, 4 the graphics card is busy (try later), anything else failed.
"""
import collections, json, os, re, subprocess, sys, unicodedata

HERE = os.path.dirname(os.path.abspath(__file__))
os.environ.update(TORCH_HOME=os.path.join(HERE, 'models', 'torch'), HF_HUB_OFFLINE='1')
BANGLA = 0.45          # share of Bangla the detector must hear; other languages came out at 0.24 or less
UNSURE = -0.25         # below this the model is usually inventing words over instruments


def yield_to_the_user():
    if os.name == 'nt':
        import ctypes
        k = ctypes.windll.kernel32
        k.GetCurrentProcess.restype = ctypes.c_void_p
        k.SetPriorityClass(ctypes.c_void_p(k.GetCurrentProcess()), 0x4000)  # below normal


def card_is_free():
    try:
        out = subprocess.run(['nvidia-smi', '--query-gpu=memory.free,utilization.gpu', '--format=csv,noheader,nounits'],
                             capture_output=True, text=True, timeout=15, creationflags=0x08000000 if os.name == 'nt' else 0).stdout
        free, busy = (int(v) for v in out.splitlines()[0].split(','))
        return free >= 3500 and busy <= 60
    except Exception:
        return False


def decode(path):
    import av, numpy as np
    with av.open(path) as c:
        r = av.AudioResampler(format='fltp', layout='stereo', rate=44100)
        parts = [o.to_ndarray() for f in c.decode(audio=0) for o in r.resample(f)] + [o.to_ndarray() for o in r.resample(None)]
    return np.concatenate(parts, 1).astype(np.float32)


def voice(stereo):
    """Only the singer, at the 16 kHz mono the speech model wants."""
    import numpy as np, torch, torchaudio
    from demucs.apply import apply_model
    from demucs.pretrained import get_model
    m = get_model('htdemucs').cuda().eval()
    x = torch.from_numpy(np.ascontiguousarray(stereo)); ref = x.mean(0); mu, sd = ref.mean(), ref.std() + 1e-8
    with torch.no_grad():
        y = apply_model(m, ((x - mu) / sd)[None].cuda(), split=True, overlap=0.25)[0]
    v = (y[m.sources.index('vocals')].cpu() * sd + mu).mean(0)
    del m, y
    torch.cuda.empty_cache()
    return torchaudio.functional.resample(v, 44100, 16000).clamp(-1, 1).numpy()


def phrases(x, longest=14.0):
    """Cuts at the singer's pauses, so no word is split the way fixed 30-second windows split it."""
    import numpy as np
    n = 800
    e = np.convolve(np.sqrt(np.mean(x[:len(x) // n * n].reshape(-1, n) ** 2, 1)), np.ones(3) / 3, 'same')
    on, runs, i = e > max(np.percentile(e, 95) * 0.06, 0.003), [], 0
    while i < len(on):
        if not on[i]:
            i += 1
            continue
        j = i
        while j < len(on) and on[j]: j += 1
        if runs and i - runs[-1][1] < 6: runs[-1][1] = j
        else: runs.append([i, j])
        i = j
    out, limit = [], int(longest * 20)

    def cut(a, b):
        if b - a <= limit:
            out.append((a, b))
            return
        lo, hi = a + (b - a) // 4, b - (b - a) // 4
        k = lo + int(np.argmin(e[lo:hi]))
        cut(a, k)
        cut(k, b)

    for a, b in runs:
        if b - a >= 8: cut(a, b)
    return [dict(start=max(0, a / 20 - 0.2), end=min(len(x) / 16000, b / 20 + 0.2)) for a, b in out]


def bangla_share(model, x, parts):
    import numpy as np
    y = np.concatenate([x[int(c['start'] * 16000):int(c['end'] * 16000)] for c in sorted(parts, key=lambda c: c['start'] - c['end'])[:10]])
    total = collections.Counter()
    for k in range(0, min(len(y), 16000 * 90), 16000 * 30):
        for language, p in model.detect_language(y[k:k + 16000 * 30])[2]: total[language] += p
    best = total.most_common(1)[0][0]
    return total['bn'] / sum(total.values()) if best == 'bn' else 0.0


def plain(text):
    return ''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in text).split()


def invented(text, confidence):
    w = plain(text)
    if not w: return True
    if any(len(a) >= 5 and a == b == c for a, b, c in zip(w, w[1:], w[2:])): return True
    humming = len(w) >= 2 and len(set(w)) == 1
    return confidence < UNSURE and not humming


def lines(words, most=7):
    """Phrases can run 14 seconds; a line on screen should not. Long ones break where the singer waits longest."""
    if len(words) <= most:
        return [(words[0][0], ' '.join(w for _, _, w in words))] if words else []
    edge = 2 if len(words) < 12 else 3
    # The middle wins between equal waits, so no line is left with a scrap.
    k = max(range(edge, len(words) - edge + 1), key=lambda i: words[i][0] - words[i - 1][1] - abs(i - len(words) / 2) * 0.02)
    return lines(words[:k], most) + lines(words[k:], most)


def stamp(t):
    c = max(0, round(t * 100))
    return f'[{c // 6000:02d}:{c // 100 % 60:02d}.{c % 100:02d}]'


def main(audio, target):
    yield_to_the_user()
    if not card_is_free():
        print('busy')
        return 4
    import torch
    os.add_dll_directory(os.path.join(os.path.dirname(torch.__file__), 'lib')) if os.name == 'nt' else None
    from faster_whisper import BatchedInferencePipeline, WhisperModel
    x = voice(decode(audio))
    parts = phrases(x)
    if sum(p['end'] - p['start'] for p in parts) < 15:
        print('no singing')
        return 3
    detector = WhisperModel(os.path.join(HERE, 'models', 'detect'), device='cuda', compute_type='int8_float16')
    share = bangla_share(detector, x, parts)
    del detector
    if share < BANGLA:
        print(f'not Bangla ({share:.2f})')
        return 3
    model = BatchedInferencePipeline(WhisperModel(os.path.join(HERE, 'models', 'bangla'), device='cuda', compute_type='int8_float16'))
    found, _ = model.transcribe(x, language='bn', clip_timestamps=parts, vad_filter=False, batch_size=8, beam_size=5, temperature=0.0,
                                word_timestamps=True, without_timestamps=True, max_new_tokens=160)
    written = [line for s in found if not invented(s.text, s.avg_logprob)
               for line in lines([(w.start, w.end, w.word.strip()) for w in s.words or [] if w.word.strip()])]
    if len(written) < 4:
        print('too little heard')
        return 3
    lrc = '\n'.join(stamp(t) + text for t, text in written)
    with open(target, 'w', encoding='utf-8') as f: json.dump(dict(lrc=lrc, bangla=round(share, 2)), f, ensure_ascii=False)
    print(f'written {len(written)} lines')
    return 0


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    code = main(sys.argv[1], sys.argv[2])
    sys.stdout.flush()
    os._exit(code)  # CUDA teardown can hang or crash after the work is done
