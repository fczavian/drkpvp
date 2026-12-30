#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../../DarkMC"
tmp=$(mktemp -d)
pid=''
cleanup() {
  if [[ -n $pid ]]; then kill "$pid" 2>/dev/null || true; wait "$pid" || true; fi
  python3 -c 'import shutil,sys; shutil.rmtree(sys.argv[1])' "$tmp"
}
trap cleanup EXIT
cp *.mjs package*.json make-egg.py "$tmp/"
cp ../qa/darkmc/protocol-test.mjs ../qa/darkmc/potions.mjs ../qa/darkmc/route-sdk.mjs "$tmp/"
node ../qa/darkmc/fast.mjs
node ../qa/darkmc/arena.mjs
(cd "$tmp" && python3 make-egg.py)
cmp egg-darkmc-testing.json "$tmp/egg-darkmc-testing.json"
cd "$tmp"
npm ci --ignore-scripts --no-audit --no-fund
node potions.mjs
node protocol-test.mjs
node route-sdk.mjs
umask 077
mkdir .private
node -e "require('fs').writeFileSync('.private/bearer',require('crypto').randomBytes(32).toString('hex'))"
export BIND_IP=127.0.0.1 SERVER_PORT=18082 MC_HOST=localhost MC_PORT=25565 FABRIC_ENABLED=0
node remote.mjs >ready.log &
pid=$!
for attempt in {1..100}; do
  kill -0 "$pid"
  if grep -q 'DarkMC MCP ready' ready.log; then break; fi
  sleep .1
done
grep -q 'DarkMC MCP ready' ready.log
node --input-type=module <<'JS'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {Client} from '@modelcontextprotocol/sdk/client/index.js'
import {StreamableHTTPClientTransport} from '@modelcontextprotocol/sdk/client/streamableHttp.js'
const url=new URL('http://127.0.0.1:18082/mcp')
const headers={Authorization:'Bearer '+readFileSync('.private/bearer','utf8')}
for(const [h,code] of [[{},401],[{Authorization:'Bearer wrong'},401],[{...headers,Origin:'https://untrusted.invalid'},403]])
  assert.equal((await fetch(url,{method:'POST',headers:h})).status,code)
const client=new Client({name:'local-check',version:'1'})
try {
  await client.connect(new StreamableHTTPClientTransport(url,{requestInit:{headers}}))
  assert.deepEqual((await client.listTools()).tools.map(t=>t.name).sort(),['capture','join','play','status'])
  const result=await client.callTool({name:'status',arguments:{}})
  assert.deepEqual(JSON.parse(result.content[0].text),{bots:[],fabric:false,version:'1.21.11',worker:'1.7.10'})
  console.log('PASS egg regeneration, authentication, origin, discovery and idle status')
} finally { await client.close() }
JS
