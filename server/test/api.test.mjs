import test from "node:test";
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { createServer } from "node:net";
import { fileURLToPath } from "node:url";

const serverDirectory = fileURLToPath(new URL("..", import.meta.url));

async function reservePort() {
  const socket = createServer();
  await new Promise((resolve, reject) => {
    socket.once("error", reject);
    socket.listen(0, "127.0.0.1", resolve);
  });
  const port = socket.address().port;
  await new Promise((resolve, reject) => socket.close((error) => error ? reject(error) : resolve()));
  return port;
}

test("backend HTTP contract and access controls", async (t) => {
  const port = await reservePort();
  const appToken = "test-app-token";
  const agentToken = "test-linux-agent-token";
  const child = spawn(process.execPath, ["index.mjs"], {
    cwd: serverDirectory,
    env: {
      ...process.env,
      PORT: String(port),
      APP_ACCESS_TOKEN: appToken,
      LINUX_AGENT_TOKEN: agentToken,
      GEMINI_API_KEY: "",
      NVIDIA_API_KEY: "",
      GROQ_API_KEY: "",
      OPENROUTER_API_KEY: "",
      OPENAI_API_KEY: "",
      DEEPSEEK_API_KEY: "",
      ANTHROPIC_API_KEY: ""
    },
    stdio: "ignore"
  });
  const base = `http://127.0.0.1:${port}`;
  let started = false;

  try {
    for (let attempt = 0; attempt < 50; attempt += 1) {
      if (child.exitCode !== null) throw new Error(`Backend exited with code ${child.exitCode}`);
      try {
        const response = await fetch(base + "/health");
        if (response.ok) {
          started = true;
          break;
        }
      } catch {}
      await new Promise((resolve) => setTimeout(resolve, 100));
    }
    assert.equal(started, true, "backend should start and answer /health");

    await t.test("health reports a live backend with no configured providers", async () => {
      const response = await fetch(base + "/health");
      const body = await response.json();
      assert.equal(response.status, 200);
      assert.equal(body.ok, true);
      assert.equal(body.apiConfigured, false);
      assert.deepEqual(body.configuredProviders, []);
      assert.equal(body.accessCodeRequired, true);
    });

    await t.test("provider list never marks absent API keys as configured", async () => {
      const response = await fetch(base + "/v1/providers");
      const body = await response.json();
      assert.equal(response.status, 200);
      assert.ok(body.providers.length >= 1);
      assert.ok(body.providers.every((provider) => provider.configured === false));
    });

    await t.test("assistant endpoint rejects requests without the app token", async () => {
      const response = await fetch(base + "/v1/assistant/respond", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ message: "test" })
      });
      assert.equal(response.status, 401);
    });

    await t.test("assistant endpoint explains when no provider is configured", async () => {
      const response = await fetch(base + "/v1/assistant/respond", {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-app-token": appToken
        },
        body: JSON.stringify({ message: "test", provider: "auto" })
      });
      const body = await response.json();
      assert.equal(response.status, 503);
      assert.match(body.error, /API anahtarı/);
    });

    await t.test("Linux terminal rejects commands outside the fixed allowlist", async () => {
      const response = await fetch(base + "/v1/linux/terminal/command", {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-app-token": appToken
        },
        body: JSON.stringify({ command: "arbitrary-command" })
      });
      assert.equal(response.status, 400);
    });

    await t.test("Linux status requires the app access token", async () => {
      const response = await fetch(base + "/v1/linux/status");
      assert.equal(response.status, 401);
    });

    await t.test("Linux heartbeat rejects an invalid agent token", async () => {
      const response = await fetch(base + "/v1/linux/heartbeat", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({
          hostname: "test-linux",
          cpuPercent: 12,
          memoryTotalBytes: 1024,
          memoryUsedBytes: 512,
          diskTotalBytes: 4096,
          diskUsedBytes: 2048,
          uptimeSeconds: 120
        })
      });
      assert.equal(response.status, 401);
    });

    await t.test("Linux heartbeat accepts authenticated system metrics", async () => {
      const response = await fetch(base + "/v1/linux/heartbeat", {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-linux-agent-token": agentToken
        },
        body: JSON.stringify({
          hostname: "test-linux",
          platform: "Linux",
          architecture: "x86_64",
          cpuPercent: 12,
          memoryTotalBytes: 1024,
          memoryUsedBytes: 512,
          diskTotalBytes: 4096,
          diskUsedBytes: 2048,
          uptimeSeconds: 120
        })
      });
      const body = await response.json();
      assert.equal(response.status, 200);
      assert.equal(body.ok, true);
    });

    await t.test("authenticated Linux status returns the latest heartbeat", async () => {
      const response = await fetch(base + "/v1/linux/status", {
        headers: { "x-app-token": appToken }
      });
      const body = await response.json();
      assert.equal(response.status, 200);
      assert.equal(body.online, true);
      assert.equal(body.hostname, "test-linux");
      assert.equal(body.cpuPercent, 12);
    });

    await t.test("terminal command completes the authenticated agent round trip", async () => {
      const queuedResponse = await fetch(base + "/v1/linux/terminal/command", {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-app-token": appToken
        },
        body: JSON.stringify({ command: "whoami" })
      });
      const queued = await queuedResponse.json();
      assert.equal(queuedResponse.status, 202);
      assert.equal(queued.status, "queued");
      assert.ok(queued.requestId);

      const nextResponse = await fetch(base + "/v1/linux/terminal/next", {
        headers: { "x-linux-agent-token": agentToken }
      });
      const next = await nextResponse.json();
      assert.equal(nextResponse.status, 200);
      assert.equal(next.requestId, queued.requestId);
      assert.equal(next.command, "whoami");

      const resultResponse = await fetch(base + "/v1/linux/terminal/result", {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-linux-agent-token": agentToken
        },
        body: JSON.stringify({ requestId: queued.requestId, output: "user" })
      });
      assert.equal(resultResponse.status, 200);

      const pollResponse = await fetch(base + "/v1/linux/terminal/result/" + queued.requestId, {
        headers: { "x-app-token": appToken }
      });
      const result = await pollResponse.json();
      assert.equal(pollResponse.status, 200);
      assert.equal(result.status, "done");
      assert.equal(result.output, "user");
    });
  } finally {
    child.kill("SIGTERM");
    if (child.exitCode === null) {
      await new Promise((resolve) => child.once("exit", resolve));
    }
  }
});
