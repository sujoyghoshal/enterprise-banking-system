#!/bin/bash
# Live smoke test against running auth-service (:8081) and account-service (:8082).
# Reads the bootstrap admin from .env and never prints secrets.
# Wait about a minute between runs (and after newman): the auth rate limit is per IP and per minute.
set -u
cd "$(dirname "$0")/../.."
TMP=$(mktemp)
AE=$(grep '^ADMIN_BOOTSTRAP_EMAIL=' .env | cut -d= -f2-); AP=$(grep '^ADMIN_BOOTSTRAP_PASSWORD=' .env | cut -d= -f2-)
A=http://localhost:8081/api/v1/auth; C=http://localhost:8082/api/v1
pass=0; fail=0
check(){ if [ "$2" = "$3" ]; then echo "PASS $1 ($3)"; pass=$((pass+1)); else echo "FAIL $1 expected $2 got $3"; fail=$((fail+1)); fi; }
req(){ curl -s -o "$TMP" -w '%{http_code}' "$@"; }
body(){ cat "$TMP"; }
jq_(){ python3 -c "import sys,json;d=json.load(sys.stdin);print(eval('d'+sys.argv[1]))" "$1"; }
EM="e2e-$(date +%s)@example.com"; PW='Str0ng-Passw0rd!'
check "register" 201 $(req -X POST $A/register -H 'Content-Type: application/json' -d "{\"email\":\"$EM\",\"password\":\"$PW\",\"fullName\":\"Asha Rao\"}")
check "register duplicate" 409 $(req -X POST $A/register -H 'Content-Type: application/json' -d "{\"email\":\"$EM\",\"password\":\"$PW\",\"fullName\":\"Asha Rao\"}")
check "register weak password" 400 $(req -X POST $A/register -H 'Content-Type: application/json' -d '{"email":"x@example.com","password":"short","fullName":"X"}')
check "login wrong password" 401 $(req -X POST $A/login -H 'Content-Type: application/json' -d "{\"email\":\"$EM\",\"password\":\"Wrong-Passw0rd!\"}")
check "login" 200 $(req -X POST $A/login -H 'Content-Type: application/json' -d "{\"email\":\"$EM\",\"password\":\"$PW\"}")
AT=$(body | jq_ "['accessToken']"); RT=$(body | jq_ "['refreshToken']")
echo "  token alg: $(echo $AT | cut -d. -f1 | base64 -d 2>/dev/null | python3 -c 'import sys,json;print(json.load(sys.stdin)["alg"])' 2>/dev/null)"
check "me" 200 $(req $A/me -H "Authorization: Bearer $AT")
check "me tampered token" 401 $(req $A/me -H "Authorization: Bearer ${AT%?}x")
check "refresh" 200 $(req -X POST $A/refresh -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$RT\"}")
AT=$(body | jq_ "['accessToken']"); RT2=$(body | jq_ "['refreshToken']")
check "refresh reuse of old token" 401 $(req -X POST $A/refresh -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$RT\"}")
echo "  code: $(body | jq_ "['code']")"
check "rotated token now revoked (family)" 401 $(req -X POST $A/refresh -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$RT2\"}")
check "login again" 200 $(req -X POST $A/login -H 'Content-Type: application/json' -d "{\"email\":\"$EM\",\"password\":\"$PW\"}")
AT=$(body | jq_ "['accessToken']"); RT=$(body | jq_ "['refreshToken']")
check "create account (JWT verified via JWKS)" 201 $(req -X POST $C/accounts -H "Authorization: Bearer $AT" -H 'Content-Type: application/json' -d '{"accountType":"SAVINGS","nickname":"Salary"}')
ID=$(body | jq_ "['id']"); echo "  number: $(body | jq_ "['accountNumber']") status: $(body | jq_ "['status']")"
check "list my accounts" 200 $(req $C/accounts -H "Authorization: Bearer $AT")
check "get account" 200 $(req $C/accounts/$ID -H "Authorization: Bearer $AT")
check "customer on admin endpoint" 403 $(req -X PATCH $C/admin/accounts/$ID/status -H "Authorization: Bearer $AT" -H 'Content-Type: application/json' -d '{"status":"ACTIVE"}')
check "no token" 401 $(req $C/accounts)
check "admin login" 200 $(req -X POST $A/login -H 'Content-Type: application/json' -d "{\"email\":\"$AE\",\"password\":\"$AP\"}")
ADM=$(body | jq_ "['accessToken']")
check "admin approval queue" 200 $(req "$C/admin/accounts?status=PENDING_APPROVAL" -H "Authorization: Bearer $ADM")
check "admin approves" 200 $(req -X PATCH $C/admin/accounts/$ID/status -H "Authorization: Bearer $ADM" -H 'Content-Type: application/json' -d '{"status":"ACTIVE"}')
check "balance" 200 $(req $C/accounts/$ID/balance -H "Authorization: Bearer $AT")
echo "  balance: $(body)"
check "deactivate without reason" 422 $(req -X PATCH $C/admin/accounts/$ID/status -H "Authorization: Bearer $ADM" -H 'Content-Type: application/json' -d '{"status":"INACTIVE"}')
check "deactivate with reason" 200 $(req -X PATCH $C/admin/accounts/$ID/status -H "Authorization: Bearer $ADM" -H 'Content-Type: application/json' -d '{"status":"INACTIVE","reason":"Customer request"}')
EM2="e2e2-$(date +%s)@example.com"
req -X POST $A/register -H 'Content-Type: application/json' -d "{\"email\":\"$EM2\",\"password\":\"$PW\",\"fullName\":\"Ravi\"}" >/dev/null
req -X POST $A/login -H 'Content-Type: application/json' -d "{\"email\":\"$EM2\",\"password\":\"$PW\"}" >/dev/null; AT2=$(body | jq_ "['accessToken']")
check "other customer sees 404" 404 $(req $C/accounts/$ID -H "Authorization: Bearer $AT2")
check "logout" 204 $(req -X POST $A/logout -H "Authorization: Bearer $AT" -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$RT\"}")
check "refresh after logout" 401 $(req -X POST $A/refresh -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$RT\"}")
check "jwks public" 200 $(req http://localhost:8081/.well-known/jwks.json)
check "swagger auth" 200 $(req http://localhost:8081/v3/api-docs); check "swagger account" 200 $(req http://localhost:8082/v3/api-docs)
check "CORS preflight allowed origin" 200 $(req -X OPTIONS $C/accounts -H 'Origin: http://localhost:5173' -H 'Access-Control-Request-Method: GET')
check "CORS preflight evil origin" 403 $(req -X OPTIONS $C/accounts -H 'Origin: http://evil.example' -H 'Access-Control-Request-Method: GET')
codes=""; for i in $(seq 1 12); do codes="$codes $(req -X POST $A/login -H 'Content-Type: application/json' -d '{"email":"nobody@example.com","password":"Wrong-Passw0rd!"}')"; done
echo "  rate-limit codes:$codes"; case "$codes" in *429*) check "rate limit 429" ok ok;; *) check "rate limit 429" ok missing;; esac
rm -f "$TMP"; echo "RESULT pass=$pass fail=$fail"
