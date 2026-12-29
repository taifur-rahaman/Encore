#!/usr/bin/env bash
# Installs the lyrics writer beside Encore's data. About 7 GB. Needs Python 3.12 and an NVIDIA card. Git Bash.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; to="${1:-$LOCALAPPDATA/Encore/lyrics-writer}"; mkdir -p "$to/models"
[ -d "$to/venv" ] || python -m venv "$to/venv"
py="$to/venv/Scripts/python"; pip() { "$py" -m pip install -q --disable-pip-version-check --no-cache-dir "$@"; }
pip torch==2.14.1 torchaudio --index-url https://download.pytorch.org/whl/cu126
pip -r "$here/requirements.txt"
cp "$here/writer.py" "$to/writer.py"
HF_HUB_DISABLE_TELEMETRY=1 "$py" -I - "$(cygpath -m "$to")" <<'P'
import sys
from huggingface_hub import snapshot_download as d
d('Systran/faster-whisper-small', local_dir=sys.argv[1] + '/models/detect')
P
TORCH_HOME="$to/models/torch" HF_HUB_OFFLINE=1 "$py" -I -c "from demucs.pretrained import get_model; get_model('htdemucs')"
echo "Now put the converted Bangla model in $to/models/bangla (see README.md)."
