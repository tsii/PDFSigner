#!/usr/bin/env python3
"""Sequential ESMTP delivery client for PDFSigner — ported 1:1 from the sister
project's proven tools/smtp_delivery.py (Garmin Nav Data Updater, CP-S5 pattern;
client-directed 2026-11-30 after two encoding-failed deliveries from a
hand-rolled EmailMessage serialization).

Design points preserved verbatim from the proven implementation:
  * one TCP connection, one command per round-trip, every reply fully read and
    code-checked; any unexpected code aborts with the transcript written;
  * multi-line replies consumed to the terminating line;
  * the text part is declared 8bit and MAIL FROM carries BODY=8BITMIME (the
    relay advertises it; no silent downgrade);
  * attachments: base64 wrapped at 76 chars with CRLF line endings;
  * the message is dot-stuffed and uses CRLF line endings;
  * sendall(payload) then sendall("." + CRLF) — no smtplib.

Usage:
  python3 tools/smtp_delivery.py --message docs/delivery/MAIL_<x>.md \
      --attachment artifacts/t15/<file>.apk --log artifacts/t15/ESMTP_SEND.log
"""

from __future__ import annotations

import argparse
import base64
import mimetypes
import os
import socket
import sys
import time
from email.header import Header
from email.utils import formatdate, make_msgid

CRLF = b"\r\n"


class SmtpError(RuntimeError):
    pass


class Transcript:
    def __init__(self, path: str | None) -> None:
        self.lines: list[str] = []
        self.path = path

    def add(self, line: str) -> None:
        self.lines.append(line)
        print(line, flush=True)

    def flush(self) -> None:
        if not self.path:
            return
        with open(self.path, "w", encoding="utf-8") as fh:
            fh.write("\n".join(self.lines) + "\n")


class SmtpSession:
    def __init__(self, host: str, port: int, client_name: str, transcript: Transcript,
                 timeout: float = 300.0) -> None:
        self.transcript = transcript
        self.sock = socket.create_connection((host, port), timeout=timeout)
        self.sock.settimeout(timeout)
        self.file = self.sock.makefile("rb")
        self.client_name = client_name

    def read_reply(self) -> tuple[int, str]:
        raw_lines: list[str] = []
        while True:
            line = self.file.readline()
            if not line:
                raise SmtpError("connection closed while waiting for a reply")
            text = line.decode("utf-8", "replace").rstrip("\r\n")
            raw_lines.append(text)
            self.transcript.add("S: " + text)
            if len(text) < 4 or text[3] != "-":
                break
        code_text = raw_lines[-1][:3]
        if not code_text.isdigit():
            raise SmtpError(f"unparsable reply: {raw_lines[-1]!r}")
        return int(code_text), "\n".join(raw_lines)

    def expect(self, wanted: int, step: str) -> str:
        code, text = self.read_reply()
        if code != wanted:
            raise SmtpError(f"{step}: expected {wanted}, got {code}: {text!r}")
        return text

    def command(self, line: str, wanted: int, step: str) -> str:
        self.transcript.add("C: " + line)
        self.sock.sendall(line.encode("utf-8") + CRLF)
        return self.expect(wanted, step)

    def close(self) -> None:
        try:
            self.file.close()
        finally:
            self.sock.close()


def encode_header(value: str) -> str:
    if value.isascii():
        return value
    return Header(value, "utf-8").encode()


def build_mime(headers: dict[str, str], body_text: str,
               attachments: list[str]) -> tuple[bytes, str]:
    boundary = "=_pdfsigner_%d_%d" % (int(time.time()), os.getpid())
    message_id = make_msgid(domain="ii.de")

    head = [
        f"Date: {formatdate(localtime=True, usegmt=False)}",
        f"Message-ID: {message_id}",
        f"From: {headers['from']}",
        f"To: {headers['to']}",
        f"Subject: {encode_header(headers['subject'])}",
        "MIME-Version: 1.0",
        f'Content-Type: multipart/mixed; boundary="{boundary}"',
        "",
        f"--{boundary}",
        'Content-Type: text/plain; charset="utf-8"',
        "Content-Transfer-Encoding: 8bit",
        "",
    ]
    body = body_text.replace("\r\n", "\n").replace("\n", "\r\n").rstrip("\r\n")

    chunks: list[bytes] = [("\r\n".join(head) + "\r\n" + body + "\r\n").encode("utf-8")]

    for path in attachments:
        name = os.path.basename(path)
        ctype = mimetypes.guess_type(name)[0] or "application/octet-stream"
        if name.endswith(".apk"):
            ctype = "application/vnd.android.package-archive"
        chunks.append(
            (
                f"--{boundary}\r\n"
                f'Content-Type: {ctype}; name="{name}"\r\n'
                "Content-Transfer-Encoding: base64\r\n"
                f'Content-Disposition: attachment; filename="{name}"\r\n'
                "\r\n"
            ).encode("utf-8")
        )
        with open(path, "rb") as fh:
            data = fh.read()
        b64 = base64.b64encode(data).decode("ascii")
        wrapped = "\r\n".join(b64[i:i + 76] for i in range(0, len(b64), 76))
        chunks.append(wrapped.encode("ascii") + CRLF)

    chunks.append(f"--{boundary}--\r\n".encode("utf-8"))
    return b"".join(chunks), message_id


def dot_stuff(payload: bytes) -> bytes:
    out: list[bytes] = []
    for line in payload.split(b"\r\n"):
        out.append(b"." + line if line.startswith(b".") else line)
    return b"\r\n".join(out)


def parse_message(path: str) -> tuple[dict[str, str], str]:
    with open(path, encoding="utf-8") as fh:
        text = fh.read()
    if "{{" in text:
        raise SmtpError(f"{path} still contains an unfilled placeholder")
    raw_headers, _, body = text.partition("\n\n")
    fields: dict[str, str] = {}
    for line in raw_headers.splitlines():
        if ":" not in line:
            continue
        key, value = line.split(":", 1)
        fields[key.strip().lower()] = value.strip()
    for needed in ("from", "to", "subject"):
        if needed not in fields:
            raise SmtpError(f"{path}: missing {needed} header")
    return fields, body


def main(argv: list[int] | list[str]) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="mail.ii.de")
    ap.add_argument("--port", type=int, default=25)
    ap.add_argument("--message", required=True)
    ap.add_argument("--attachment", action="append", default=[])
    ap.add_argument("--log", default=None)
    ap.add_argument("--client-name", default="pdfsigner-build.local")
    args = ap.parse_args(argv)

    transcript = Transcript(args.log)
    transcript.add("# ESMTP delivery — %s" % time.strftime("%Y-%m-%d %H:%M:%S %Z"))
    transcript.add(f"# target: {args.host}:{args.port} · mode: SINGLE CONNECTION, SEQUENTIAL")
    for att in args.attachment:
        st = os.stat(att)
        transcript.add(f"# attachment: {att} {st.st_size} B")
        transcript.add(f"#   sha256 {__import__('hashlib').sha256(open(att, 'rb').read()).hexdigest()}")
    transcript.add("")

    headers, body = parse_message(args.message)
    payload, message_id = build_mime(headers, body, args.attachment)
    payload = dot_stuff(payload)
    transcript.add(f"# message: {len(payload)} octets on the wire · Message-ID {message_id}")
    transcript.add("")

    session = SmtpSession(args.host, args.port, args.client_name, transcript)
    try:
        session.expect(220, "greeting")
        session.command(f"EHLO {args.client_name}", 250, "EHLO")
        session.command(
            f"MAIL FROM:<{headers['from']}> BODY=8BITMIME", 250, "MAIL FROM")
        session.command(f"RCPT TO:<{headers['to']}>", 250, "RCPT TO")
        session.command("DATA", 354, "DATA")
        transcript.add(f"C: <message: {len(payload)} octets>")
        session.sock.sendall(payload)
        transcript.add("C: .")
        session.sock.sendall(b"." + CRLF)
        final = session.expect(250, "end-of-data")
        session.command("QUIT", 221, "QUIT")
    except SmtpError as exc:
        transcript.add(f"# ABORT: {exc}")
        transcript.flush()
        session.close()
        return 1

    session.close()
    transcript.add("")
    transcript.add("# result: ACCEPTED by the relay")
    transcript.add("# queue/final response: " + " | ".join(final.splitlines()))
    transcript.flush()
    print("# QUEUE-RESPONSE: " + " | ".join(final.splitlines()))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
