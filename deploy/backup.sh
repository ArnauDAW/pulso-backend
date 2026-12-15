#!/bin/sh
# Copias de seguridad de PULSO (servicio «backup» del docker-compose).
#
# Cada día a la hora BACKUP_AT (por defecto 03:30) guarda en /backups db-AAAA-MM-DD.sql.gz
# y borra las copias con más de BACKUP_KEEP_DAYS días (por defecto 14).
# Al arrancar hace una copia si todavía no hay ninguna de hoy.
set -u

KEEP="${BACKUP_KEEP_DAYS:-14}"
AT="${BACKUP_AT:-03:30}"
DIR=/backups

backup() {
  day=$(date +%F)
  echo "[backup] $(date '+%F %T') empezando copia del $day"

  if pg_dump --no-owner --no-acl | gzip > "$DIR/db-$day.sql.gz.tmp" \
      && gzip -t "$DIR/db-$day.sql.gz.tmp" \
      && [ "$(gzip -dc "$DIR/db-$day.sql.gz.tmp" | head -c 200 | wc -c)" -gt 0 ]; then
    mv "$DIR/db-$day.sql.gz.tmp" "$DIR/db-$day.sql.gz"
    echo "[backup] base de datos: db-$day.sql.gz ($(du -h "$DIR/db-$day.sql.gz" | cut -f1))"
  else
    rm -f "$DIR/db-$day.sql.gz.tmp"
    echo "[backup] ERROR: no se ha podido copiar la base de datos"
  fi

  find "$DIR" -maxdepth 1 -type f -name 'db-*.sql.gz' -mtime +"$KEEP" -print -delete \
    | sed 's/^/[backup] borrada copia antigua: /'
}

mkdir -p "$DIR"
[ -f "$DIR/db-$(date +%F).sql.gz" ] || backup

while true; do
  if [ "$(date +%H:%M)" = "$AT" ] && [ ! -f "$DIR/db-$(date +%F).sql.gz" ]; then
    backup
  fi
  sleep 30
done
