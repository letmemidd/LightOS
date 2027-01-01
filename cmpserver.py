"""Server preview LightOS: sajikan preview/compare.html di '/' (port 8000).

Jalankan dari root repo:  python3 cmpserver.py
Folder yang disajikan: preview/ (compare.html, index.html, user-shot.jpg, fonts/).
"""
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer


class Handler(SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory="preview", **kwargs)

    def translate_path(self, path):
        if path in ("", "/"):
            path = "/compare.html"
        return super().translate_path(path)


if __name__ == "__main__":
    server = ThreadingHTTPServer(("0.0.0.0", 8000), Handler)
    print("LightOS compare server: http://0.0.0.0:8000/ (folder preview/)", flush=True)
    server.serve_forever()
