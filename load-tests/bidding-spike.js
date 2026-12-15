import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

const acceptedBids = new Counter('bids_accepted_201');
const rejectedBusiness = new Counter('bids_rejected_422');
const optimisticConflicts = new Counter('bids_conflict_409');
const otherErrors = new Counter('bids_other_errors');

const BASE_URL = __ENV.BASE_URL || 'http://localhost:3000/api/v1';
const VUS = Number(__ENV.VUS || 150);
const ITERATIONS_PER_VU = Number(__ENV.ITERATIONS || 3);

export const options = {
  setupTimeout: '60s',
  scenarios: {
    concurrent_bidders: {
      executor: 'per-vu-iterations',
      vus: VUS,
      iterations: ITERATIONS_PER_VU,
      maxDuration: '60s',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<500'],
    bids_other_errors: ['count==0'],
  },
};

function jsonHeaders(token) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  return headers;
}

export function setup() {
  const runId = Date.now();

  // 1. Регистрација на продавач и креирање на 1 целна аукција
  const sellerRes = http.post(
    `${BASE_URL}/auth/register`,
    JSON.stringify({
      email: `seller-load-${runId}@bidtrax.com`,
      displayName: 'Load Seller',
      password: 'StrongPass123!',
    }),
    { headers: jsonHeaders() }
  );

  check(sellerRes, { 'seller registered (201)': (r) => r.status === 201 });
  const sellerToken = sellerRes.json('accessToken');

  const endsAt = new Date(Date.now() + 30 * 60 * 1000).toISOString();
  const auctionRes = http.post(
    `${BASE_URL}/auctions`,
    JSON.stringify({
      title: `Concurrency Stress Auction ${runId}`,
      description: 'k6 high-contention bidding benchmark',
      startingPrice: 100.0,
      endsAt: endsAt,
    }),
    { headers: jsonHeaders(sellerToken) }
  );

  check(auctionRes, { 'auction created (201)': (r) => r.status === 201 });
  const auctionId = auctionRes.json('id');

  // 2. Регистрација на VUS купувачи со посебни JWT токени
  const tokens = [];
  for (let i = 0; i < VUS; i++) {
    const bidderRes = http.post(
      `${BASE_URL}/auth/register`,
      JSON.stringify({
        email: `bidder-${runId}-${i}@bidtrax.com`,
        displayName: `Bidder ${i}`,
        password: 'StrongPass123!',
      }),
      { headers: jsonHeaders() }
    );
    if (bidderRes.status === 201) {
      tokens.push(bidderRes.json('accessToken'));
    }
  }

  return { auctionId, tokens };
}

export default function (data) {
  const token = data.tokens[(__VU - 1) % data.tokens.length];

  const currentRes = http.get(`${BASE_URL}/auctions/${data.auctionId}`, {
    headers: jsonHeaders(token),
  });

  const currentPrice =
    currentRes.status === 200 ? Number(currentRes.json('currentPrice')) : 100.0;

 
  const bidAmount = Number((currentPrice + Math.floor(Math.random() * 5) + 1).toFixed(2));

  const bidRes = http.post(
    `${BASE_URL}/auctions/${data.auctionId}/bids`,
    JSON.stringify({ amount: bidAmount }),
    { headers: jsonHeaders(token) }
  );

  if (bidRes.status === 201 || bidRes.status === 200) {
    acceptedBids.add(1);
  } else if (bidRes.status === 422 || bidRes.status === 400) {
    rejectedBusiness.add(1);
  } else if (bidRes.status === 409) {
    optimisticConflicts.add(1);
  } else {
    otherErrors.add(1);
  }

  sleep(0.05);
}

export function handleSummary(data) {
  const accepted = data.metrics.bids_accepted_201?.values?.count || 0;
  const rejected = data.metrics.bids_rejected_422?.values?.count || 0;
  const conflicts = data.metrics.bids_conflict_409?.values?.count || 0;
  const errors = data.metrics.bids_other_errors?.values?.count || 0;
  const total = accepted + rejected + conflicts + errors;
  const p95 = (data.metrics.http_req_duration?.values?.['p(95)'] || 0).toFixed(2);
  const p99 = (data.metrics.http_req_duration?.values?.['p(99)'] || 0).toFixed(2);

  const summary = `
=== Bidtrax Concurrency Load Test Summary ===
Total Bid Attempts : ${total} (${VUS} VUs x ${ITERATIONS_PER_VU} iterations)
Accepted (201)     : ${accepted}
Business Rejected  : ${rejected} (422 - stale/lower bid)
Lock Conflicts     : ${conflicts} (409 - OptimisticLockingFailureException)
Unexpected Errors  : ${errors} (5xx / network)
Latency p95        : ${p95} ms
Latency p99        : ${p99} ms
=============================================
`;

  return {
    stdout: summary,
  };
}