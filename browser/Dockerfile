# Spotlight im Browser: Bild-in-Bild als Webseite, gesteuert wie die App auf dem Stick.
# Braucht nur Python aus der Standardbibliothek, keine weiteren Pakete.
FROM python:3.15-alpine

ARG VERSION=0.0.0
ENV SPOTLIGHT_VERSION=$VERSION \
    SPOTLIGHT_DATEN=/data \
    SPOTLIGHT_PORT=8765 \
    PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1

WORKDIR /app
COPY spotlight_browser ./spotlight_browser

# Startet als root, übergibt den Datenordner an PUID:PGID (Vorgabe 99:100, auf Unraid „nobody:users“)
# und läuft dann als dieser Nutzer weiter. Mit --user gestartet, bleibt es bei dem angegebenen Nutzer.
ENV PUID=99 PGID=100
VOLUME /data
EXPOSE 8765

HEALTHCHECK --interval=30s --timeout=5s --start-period=5s \
  CMD python -c "import os,urllib.request;urllib.request.urlopen('http://127.0.0.1:'+os.environ['SPOTLIGHT_PORT']+'/gesund',timeout=3)"

CMD ["python", "-m", "spotlight_browser"]
