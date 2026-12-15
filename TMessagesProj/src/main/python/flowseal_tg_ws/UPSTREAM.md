Transport based on https://github.com/Flowseal/tg-ws-proxy
Commit: 3fc8b9ee984fc36f52d59b2323735dc8d681864d
License: MIT (see LICENSE).
android.py is the LinkiGram lifecycle adapter. Desktop UI dependencies are not used.
LinkiGram changes: bounded wait for the first pooled socket, staggered TLS handshakes and streaming packet splitting.
