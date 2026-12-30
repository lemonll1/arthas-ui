import { t } from "@/i18n";

export type ArthasResult = Record<string, any> & {
  type?: string;
  jobId?: number;
};

export type ArthasResponse = {
  state?: string;
  message?: string;
  sessionId?: string;
  consumerId?: string;
  body?: {
    command?: string;
    jobStatus?: string;
    results?: ArthasResult[];
    [key: string]: any;
  };
  [key: string]: any;
};

export type CommandOutcome = {
  command: string;
  ok: boolean;
  state: string;
  message: string;
  results: ArthasResult[];
  response: ArthasResponse;
  durationMs: number;
};

export type ExecuteCommandOptions = {
  execTimeout?: number;
};

export const DEFAULT_EXEC_TIMEOUT = 30000;

function getFailureMessage(response: ArthasResponse, results: ArthasResult[]) {
  const failedResult = results.find(
    (result) => result.type === "status" && Number(result.statusCode) !== 0,
  );
  if (failedResult?.message) {
    return String(failedResult.message);
  }
  if (response.message) {
    return response.message;
  }
  if (response.state === "INTERRUPTED") {
    return t("api.executionTimeout");
  }
  return t("api.executionFailed", { state: response.state || "UNKNOWN" });
}

/**
 * Execute one stateless Arthas command through the existing HTTP API.
 *
 * One-time sessions are created by Arthas itself, so learning pages and the
 * command lab do not need to own or reuse the legacy session state machine.
 */
export async function executeCommand(
  rawCommand: string,
  options: ExecuteCommandOptions = {},
): Promise<CommandOutcome> {
  const command = rawCommand.trim();
  if (!command) {
    throw new Error(t("api.emptyCommand"));
  }
  if (/[\r\n]/.test(command)) {
    throw new Error(t("api.singleCommandOnly"));
  }

  const startedAt = performance.now();
  let httpResponse: Response;
  try {
    httpResponse = await fetch("/api", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        action: "exec",
        command,
        execTimeout: options.execTimeout ?? DEFAULT_EXEC_TIMEOUT,
      }),
    });
  } catch (error) {
    throw new Error(
      t("api.connectionFailed", {
        message: error instanceof Error ? error.message : String(error),
      }),
    );
  }

  const responseText = await httpResponse.text();
  let response: ArthasResponse;
  try {
    response = responseText ? JSON.parse(responseText) : {};
  } catch (_error) {
    throw new Error(
      t("api.invalidResponse", { status: httpResponse.status }),
    );
  }

  const results = Array.isArray(response.body?.results)
    ? response.body?.results ?? []
    : [];
  const state = String(response.state || "UNKNOWN");
  const hasFailedStatus = results.some(
    (result) => result.type === "status" && Number(result.statusCode) !== 0,
  );
  const ok = httpResponse.ok && state === "SUCCEEDED" && !hasFailedStatus;

  return {
    command,
    ok,
    state,
    message: ok ? "" : getFailureMessage(response, results),
    results,
    response,
    durationMs: Math.round(performance.now() - startedAt),
  };
}
