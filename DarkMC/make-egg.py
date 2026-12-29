import json
def variable(name,key,default,description,rules):
    return dict(name=name,description=description,env_variable=key,default_value=default,user_viewable=True,user_editable=False,rules=rules,field_type="text")
egg={
 "_comment":"DarkMC Testing for Wings. Pull the image from GHCR.",
 "meta":{"version":"PTDL_v2","update_url":None},
 "exported_at":"2026-01-01T00:00:00+00:00",
 "name":"DarkMC Testing 1.3 Nginx","author":"darkmc@example.org",
 "description":"Private Minecraft Java 1.21.11 QA worker. Bind Wings to 127.0.0.1:25583 behind host Nginx. Never use a public allocation.",
 "features":None,"docker_images":{"DarkMC Testing 1.3":"ghcr.io/fczavian/darkmc-testing:1.3"},
 "file_denylist":[".private/**"],
 "startup":"/opt/darkmc/start.sh",
 "config":{"files":"{}","startup":json.dumps({"done":"DarkMC MCP ready"}),"logs":"{}","stop":"stop"},
 "scripts":{"installation":{"script":"#!/bin/sh\nset -eu\ncd /mnt/server\nmkdir -p game/mods game/practice-mcp/screenshots\necho 'DarkMC data directories ready. First boot provisions the application.'\n","container":"alpine:3.22","entrypoint":"ash"}},
 "variables":[variable("Practice host","MC_HOST","practice.example.invalid","DNS name or IPv4 reachable from the worker. No scheme or port.","required|string|max:253"),
 variable("Practice port","MC_PORT","25565","Minecraft game port, separate from the MCP allocation.","required|integer|between:1,65535"),
 variable("Fabric viewer","FABRIC_ENABLED","0","1 installs Fabric on startup and requests Microsoft device sign-in. 0 runs bots only.","required|in:0,1")]
}
with open("egg-darkmc-testing.json","w") as f:json.dump(egg,f,indent=2)
