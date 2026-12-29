# Lyrics writer

Writes timed Bangla lyrics on the PC for songs no lyrics source has. Encore for Windows starts it, one song at a time.

1. Demucs separates the voice. 2. Whisper small checks the song is Bangla. 3. A Whisper medium trained on Bangla
(`bengaliAI/tugstugi_bengaliai-asr_whisper-medium`, Apache-2.0) writes the words, phrase by phrase.

Measured on one Bangla song with published lyrics: 26% of words wrong. Ordinary Whisper large-v3: 63-78%.

Install with `setup.sh` (Git Bash). It goes to `%LOCALAPPDATA%/Encore/lyrics-writer`; `ENCORE_LYRICS_WRITER` overrides that.
The Bangla model has to be converted once, in an environment that also has `transformers`:
`ct2-transformers-converter --model <downloaded model> --output_dir bangla --copy_files tokenizer.json preprocessor_config.json --quantization float16`
