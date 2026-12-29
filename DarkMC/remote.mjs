import http from "node:http"
import { readFileSync } from "node:fs"
import { timingSafeEqual } from "node:crypto"
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js"
import { makeServer, shutdown } from "./tools.mjs"
const token = readFileSync(".private/bearer", "utf8").trim()
if (!/^[a-f0-9]{64}$/.test(token)) throw Error("Invalid bearer file")
const secret = Buffer.from("Bearer " + token)
let busy = 0,
  remaining = 120
setInterval(() => {
  remaining = 120
}, 60000).unref()
const listener = http.createServer(
  { requestTimeout: 15000, headersTimeout: 10000 },
  async (req, res) => {
    const deny = (code) => {
      res.writeHead(code)
      res.end()
    }
    res.setHeader("Cache-Control", "no-store")
    if (req.url != "/mcp") return deny(404)
    if (req.headers.origin !== undefined) return deny(403)
    const auth = Buffer.from(req.headers.authorization || "")
    if (auth.length !== secret.length || !timingSafeEqual(auth, secret)) {
      res.setHeader("WWW-Authenticate", "Bearer")
      return deny(401)
    }
    if (req.method !== "POST") {
      res.setHeader("Allow", "POST")
      return deny(405)
    }
    if (busy >= 4 || remaining-- <= 0) return deny(429)
    if (req.headers["content-length"] > 32768) return deny(413)
    if (!/^application\/json(?:;|$)/i.test(req.headers["content-type"] || ""))
      return deny(415)
    busy++
    let server
    try {
      const chunks = []
      let size = 0
      for await (const chunk of req) {
        size += chunk.length
        if (size > 32768) return deny(413)
        chunks.push(chunk)
      }
      const body = JSON.parse(Buffer.concat(chunks).toString())
      if (Array.isArray(body)) return deny(400)
      server = makeServer()
      const transport = new StreamableHTTPServerTransport({
        sessionIdGenerator: undefined,
        enableJsonResponse: true,
      })
      await server.connect(transport)
      await transport.handleRequest(req, res, body)
    } catch {
      if (!res.headersSent) deny(400)
      else res.end()
    } finally {
      busy--
      await server?.close()
    }
  },
)
listener.maxConnections = 48
listener.listen(
  Number(process.env.SERVER_PORT),
  process.env.BIND_IP || "127.0.0.1",
  () => console.log("DarkMC MCP ready"),
)
function stop() {
  shutdown()
  listener.close()
  setTimeout(() => process.exit(), 1000).unref()
}
process.on("SIGTERM", stop)
process.on("SIGINT", stop)
