#!/bin/bash
# Creates the RS256 signing key for auth-service (PKCS#8 PEM) in infrastructure/keys/ (git-ignored).
set -euo pipefail
DIR="$(cd "$(dirname "$0")/../keys" && pwd)"
KEY="$DIR/jwt-private.pem"
if [ -f "$KEY" ]; then echo "Key already exists: $KEY"; exit 0; fi
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$KEY" 2>/dev/null
chmod 600 "$KEY"
echo "Created $KEY"
echo "Set JWT_PRIVATE_KEY_PATH=$KEY in .env (or pass the PEM text as JWT_PRIVATE_KEY in containers)."
