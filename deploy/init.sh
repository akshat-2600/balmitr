#!/bin/bash
# Sourced by the official image on the first boot of a new volume.
(
  set -eu
  for secret in "$APP_PASSWORD" "$DDL_PASSWORD" "$MYSQL_PASSWORD" "$MYSQL_ROOT_PASSWORD"; do
    [[ "$secret" =~ ^[a-fA-F0-9]{64}$ ]] || { echo 'Expected 32 random bytes in hex' >&2; exit 1; }
  done
  MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'snapshot'@'%';
GRANT SELECT, SHOW VIEW ON balmitr.* TO 'snapshot'@'%';
CREATE USER 'app'@'%' IDENTIFIED BY '$APP_PASSWORD';
GRANT SELECT, INSERT, UPDATE, DELETE ON balmitr.* TO 'app'@'%';
CREATE USER 'migrator'@'%' IDENTIFIED BY '$DDL_PASSWORD';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, DROP, REFERENCES ON balmitr.* TO 'migrator'@'%';
SQL
)
