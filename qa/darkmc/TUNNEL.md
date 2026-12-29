# DarkMC 1.1.2 • Cloudflare Tunnel

Use only the separate testing worker. No VPS login or inbound web port is required.

1. Back up the worker privately and record its image, egg, MC_HOST, MC_PORT and allocation. Backups may include credentials. Remove public inbound TCP 25583 for this worker. Keep the allocation assigned. Allow outbound Cloudflare Tunnel traffic on port 7844 (TCP and UDP) and DNS.
2. In Cloudflare Zero Trust, open Networks → Connectors → Cloudflare Tunnels (or Networks → Tunnels). Create a Cloudflared tunnel named darkmc. Copy only the token from the connector installation command. Skip running the command. Treat the token as a secret.
3. Add a published application route for mcp.fizzystudio.xyz, path empty, service HTTP, URL 127.0.0.1:25583. Use the actual worker allocation port if different. Let Cloudflare create the tunnel DNS record. Check any existing record for this name before changing it. Keep the node hostname unchanged.
4. In Pterodactyl Admin → Nests import egg-darkmc-testing.json as a separate egg. Stop the testing worker. In its admin Startup settings select the new egg and ghcr.io/fczavian/darkmc-testing:1.1.2, use the egg default startup and skip reinstallation when switching eggs. If your panel requires a reinstall, provision a separate empty worker instead, using its own port in step 3. Never reinstall Practice.
5. Restore MC_HOST and MC_PORT for the intended private test target. Set FABRIC_ENABLED to 0. Enter TUNNEL_TOKEN through the HTTPS admin panel only. The variable is hidden from ordinary panel users. Panel admins and worker code can still access it. Restrict worker access. Do not paste credentials into chat, commands, logs or support screenshots.
6. Start the worker. Check both DarkMC MCP ready and Registered tunnel connection. Confirm Healthy in Cloudflare. Test https://mcp.fizzystudio.xyz/mcp without credentials. Expect 401 and WWW-Authenticate Bearer. The root returns 404. Check that raw external 25583 is inaccessible. If Cloudflare returns 502, compare the route port to SERVER_PORT and check the worker log.
7. MCP clients need the separate .private/bearer secret over HTTPS. Never use the Cloudflare token as MCP authorization. Keep the existing worker volume to preserve its key. An authorized MCP initialization and tool call are still required to verify client access.

To roll back, stop the worker, remove the published route, revoke the tunnel token, and restore the previous worker settings and 1.0 image with public ingress blocked. Keep the data volume intact.
