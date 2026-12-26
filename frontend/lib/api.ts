import { API_BASE } from "./config";

export type TokenStatus =
  | "WAITING"
  | "CALLED"
  | "SERVED"
  | "CANCELLED"
  | "NO_SHOW";

export interface EnrollResponse {
  tokenId: string;
  displayNumber: string;
  accessSecret: string;
  peopleAhead: number;
  status: TokenStatus;
}

export interface ClaimQr {
  claimId: string;
  hmacTag: string;
  expiresAt: string;
}

export interface TokenView {
  tokenId: string;
  queueId: string;
  displayNumber: string;
  status: TokenStatus;
  peopleAhead: number | null;
  counterId: string | null;
  calledAt: string | null;
  activeClaim: ClaimQr | null;
}

export interface BoardToken {
  tokenId: string;
  displayNumber: string;
  status: TokenStatus;
  counterId: string | null;
}

export interface QueueBoard {
  queueId: string;
  queueStatus: string;
  queueVersion: number;
  waiting: BoardToken[];
  called: BoardToken[];
}

export interface CallNextResponse {
  tokenId: string;
  displayNumber: string;
  claim: ClaimQr;
}

async function parseError(res: Response): Promise<never> {
  let message = res.statusText;
  try {
    const body = await res.json();
    message = body.message ?? message;
  } catch {
    /* ignore */
  }
  throw new Error(message);
}

export async function enroll(
  queueId: string,
  displayName: string,
  phone: string
): Promise<EnrollResponse> {
  const res = await fetch(`${API_BASE}/api/v1/queues/${queueId}/tokens`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ displayName, phone }),
  });
  if (!res.ok) return parseError(res);
  return res.json();
}

export async function getToken(
  tokenId: string,
  accessSecret: string
): Promise<TokenView> {
  const res = await fetch(`${API_BASE}/api/v1/tokens/${tokenId}`, {
    headers: { "X-Customer-Access-Secret": accessSecret },
  });
  if (!res.ok) return parseError(res);
  return res.json();
}

export async function cancelToken(
  tokenId: string,
  accessSecret: string
): Promise<void> {
  const res = await fetch(`${API_BASE}/api/v1/tokens/${tokenId}/cancel`, {
    method: "POST",
    headers: { "X-Customer-Access-Secret": accessSecret },
  });
  if (!res.ok) return parseError(res);
}

export async function getBoard(
  queueId: string,
  staffAuth?: string
): Promise<QueueBoard> {
  const res = await fetch(
    `${API_BASE}/api/v1/staff/queues/${queueId}/board`,
    staffAuth ? { headers: { Authorization: staffAuth } } : {}
  );
  if (!res.ok) return parseError(res);
  return res.json();
}

export async function callNext(
  queueId: string,
  counterId: string,
  staffAuth: string
): Promise<CallNextResponse> {
  const res = await fetch(
    `${API_BASE}/api/v1/staff/queues/${queueId}/call-next`,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: staffAuth,
      },
      body: JSON.stringify({ counterId }),
    }
  );
  if (!res.ok) return parseError(res);
  return res.json();
}

export async function verifyToken(
  tokenId: string,
  staffAuth: string
): Promise<void> {
  const res = await fetch(
    `${API_BASE}/api/v1/staff/tokens/${tokenId}/verify`,
    { method: "POST", headers: { Authorization: staffAuth } }
  );
  if (!res.ok) return parseError(res);
}

export async function servedToken(
  tokenId: string,
  staffAuth: string
): Promise<void> {
  const res = await fetch(
    `${API_BASE}/api/v1/staff/tokens/${tokenId}/served`,
    { method: "POST", headers: { Authorization: staffAuth } }
  );
  if (!res.ok) return parseError(res);
}

export function staffAuthHeader(user: string, pass: string): string {
  const encoded =
    typeof btoa !== "undefined"
      ? btoa(`${user}:${pass}`)
      : Buffer.from(`${user}:${pass}`).toString("base64");
  return `Basic ${encoded}`;
}

export function streamUrl(queueId: string): string {
  return `${API_BASE}/api/v1/queues/${queueId}/stream`;
}