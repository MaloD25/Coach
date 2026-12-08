"""Generate local 64 px variants for already installed club logos."""
import argparse
import hashlib
import io
from pathlib import Path

from PIL import Image

from collect_club_logos import MAX_BYTES, STORAGE, api_id, install, safe_path, validate_png


def prepare(directory):
    root = directory.absolute()
    if not safe_path(root, directory=True) or root.resolve(strict=True) != root:
        raise ValueError("Le dossier des logos doit être ordinaire et sans redirection.")
    output = root / "64"
    output.mkdir(exist_ok=True)
    if not safe_path(output, directory=True):
        raise ValueError("Dossier des variantes indisponible.")
    created = 0
    for source in sorted(root.glob("*.png")):
        identifier = api_id(source.stem)
        if not safe_path(source):
            continue
        with source.open("rb") as stream:
            data = stream.read(MAX_BYTES + 1)
        validate_png(data)
        destination = output / f"{identifier}-{hashlib.sha256(data).hexdigest()}.png"
        if safe_path(destination):
            continue
        with Image.open(io.BytesIO(data), formats=["PNG"]) as source_image:
            image = source_image.convert("RGBA")
            image.thumbnail((64, 64), Image.Resampling.LANCZOS)
            buffer = io.BytesIO()
            image.save(buffer, "PNG", optimize=True)
        if buffer.tell() < len(data):
            install(destination, buffer.getvalue())
            created += 1
    return created


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, default=STORAGE)
    try:
        print(f"Variantes créées : {prepare(parser.parse_args().directory)}")
    except (OSError, ValueError) as error:
        parser.error(str(error))
