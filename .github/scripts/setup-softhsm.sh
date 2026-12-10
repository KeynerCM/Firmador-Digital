#!/usr/bin/env bash
# Prepara un token SoftHSM desechable con una llave RSA y un certificado de firma de prueba.
# Lo usa la CI para probar el adaptador PKCS#11 sin una tarjeta física.
set -euo pipefail

WORK="${RUNNER_TEMP:-/tmp}/softhsm"
PIN="${FIRMADOR_PKCS11_PIN:?Defina FIRMADOR_PKCS11_PIN}"
LIBRARY="${FIRMADOR_PKCS11_LIBRARY:?Defina FIRMADOR_PKCS11_LIBRARY}"
mkdir -p "$WORK/tokens"

cat > "$WORK/softhsm2.conf" <<CONF
directories.tokendir = $WORK/tokens
objectstore.backend = file
log.level = ERROR
CONF
export SOFTHSM2_CONF="$WORK/softhsm2.conf"
echo "SOFTHSM2_CONF=$SOFTHSM2_CONF" >> "${GITHUB_ENV:-/dev/null}"

softhsm2-util --init-token --free --label firmador-ci --pin "$PIN" --so-pin "$PIN-so"

openssl req -x509 -newkey rsa:2048 -nodes -days 30 \
  -subj "/C=CR/O=PERSONA FISICA/CN=PERSONA PKCS11 DE PRUEBA (FIRMA)" \
  -addext "keyUsage=critical,digitalSignature,nonRepudiation" \
  -addext "basicConstraints=critical,CA:FALSE" \
  -keyout "$WORK/key.pem" -out "$WORK/cert.pem"
openssl pkcs8 -topk8 -nocrypt -in "$WORK/key.pem" -outform DER -out "$WORK/key.der"
openssl x509 -in "$WORK/cert.pem" -outform DER -out "$WORK/cert.der"

pkcs11-tool --module "$LIBRARY" --login --pin "$PIN" --token-label firmador-ci \
  --write-object "$WORK/key.der" --type privkey --id 01 --label firma --usage-sign
pkcs11-tool --module "$LIBRARY" --login --pin "$PIN" --token-label firmador-ci \
  --write-object "$WORK/cert.der" --type cert --id 01 --label firma
pkcs11-tool --module "$LIBRARY" --login --pin "$PIN" --token-label firmador-ci --list-objects

rm -f "$WORK/key.pem" "$WORK/key.der"
