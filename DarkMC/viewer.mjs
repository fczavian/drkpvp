import { Authflow } from "prismarine-auth"
import { spawn } from "node:child_process"
import { mkdirSync } from "node:fs"
function python(mode, login) {
  return new Promise((resolve, reject) => {
    const args = ["python", "/opt/darkmc/launch.py", mode]
    const child = spawn(
      login ? "xvfb-run" : args.shift(),
      login
        ? ["-a", "-s", "-screen 0 1280x720x24 -nolisten tcp", ...args]
        : args,
      { stdio: ["pipe", "inherit", "inherit"] },
    )
    child.on("error", reject)
    child.stdin.on("error", () => {})
    child.stdin.end(login ? JSON.stringify(login) : "")
    child.on("close", (code) =>
      code === 0 ? resolve() : reject(Error("Viewer failed")),
    )
  })
}
try {
  await python("install")
  mkdirSync(".private/ms", { recursive: true })
  const flow = new Authflow("DarkMCView", ".private/ms", undefined, (code) =>
    console.log(
      "Fabric account sign-in:",
      code.verification_uri,
      code.user_code,
    ),
  )
  const { token, profile } = await flow.getMinecraftJavaToken({
    fetchProfile: true,
  })
  if (!profile?.id || !token) throw Error("Missing profile")
  console.log("Launching Fabric viewer as", profile.name)
  await python("play", { token, uuid: profile.id, username: profile.name })
} catch {
  console.error(
    "Viewer unavailable. Check downloads, Microsoft login, Java ownership and game/logs/latest.log. Restart to retry.",
  )
}
