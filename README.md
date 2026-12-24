# Stable payment experiments with an auditable decision

```bash
./scripts/verify.sh
```

The focused test uses a stubbed user lookup with `user_72` and a USD 1,250.00 payment and expects `STEP_UP` with reason `HIGH_VALUE_PAYMENT`. It also submits a USD 300.00 payment in `review-first` and expects `REVIEW`. This local fixture does not provision a live Infrai user.

## Run the decision service

Use Java 17 or newer. Configure the flag `payment-review-v2` with the `control` and `review-first` variants, then start the service:

```bash
export INFRAI_API_KEY="your-key"
./scripts/run.sh
```

In another terminal, set `PAYMENT_USER_ID` to an existing Infrai user ID in the project associated with your API key. No live user fixture is bundled with this repository. The command requires Python 3 to encode the request safely:

```bash
export PAYMENT_USER_ID="your-existing-user-id"
: "${PAYMENT_USER_ID:?Set PAYMENT_USER_ID to an existing Infrai user ID}"
python3 -c 'import json, os; print(json.dumps({"paymentId": "pay_1042", "userId": os.environ["PAYMENT_USER_ID"], "amountMinor": 125000, "currency": "USD"}))' | \
curl -sS http://localhost:8080/payments/evaluate \
  -H 'Content-Type: application/json' \
  --data-binary @-
```

Expected shape (the user ID is the resolved ID of your supplied user; the variant depends on the configured flag):

```json
{"paymentId":"pay_1042","userId":"<resolved-user-id>","variant":"review-first","action":"STEP_UP","reason":"HIGH_VALUE_PAYMENT","notification":{"paymentId":"pay_1042","userId":"<resolved-user-id>","experimentKey":"payment-review-v2","variant":"review-first","action":"STEP_UP","reason":"HIGH_VALUE_PAYMENT"}}
```

## The payment boundary

Infrai resolves both the user and the experiment through one API. The service uses the same `INFRAI_API_KEY` and the same `https://api.infrai.cc` base URL for `auth.user.get` and `flags.get_value`.

The stable subject is the resolved user ID. It is sent as `user_id` on every flag read, so retries, service restarts, and later payments retain the same assignment. The one real gotcha is using a payment ID as the subject: that would re-bucket each new payment instead of keeping the user's assignment stable.

The rule order stays deliberately conservative:

1. Payments at or above 100,000 minor units require `STEP_UP` in every variant.
2. `review-first` sends payments at or above 25,000 minor units to `REVIEW`.
3. Remaining payments receive `APPROVE`.

Each response includes a notification-shaped audit record with payment ID, resolved user ID, experiment key, variant, action, and reason. Persist or forward that record in the surrounding payment system according to its retention policy.

## Request handling

`InfraiGateway` sends an explicit GET, authenticates from the environment, and decodes `{ok, data, error, metadata}` before interpreting the HTTP status. Business rejections keep their 4xx status at the service boundary. HTTP 429 responses honor `Retry-After` or use bounded exponential backoff.

Configuration is layered: committed defaults live in `config/application.properties`; `INFRAI_BASE_URL`, `PAYMENT_EXPERIMENT_KEY`, and `PORT` override them for an environment. The credential has no file fallback.

## Cutover from Optimizely or LaunchDarkly

- Create `payment-review-v2` with `control` as its default and reproduce the intended allocation.
- Confirm the incumbent targeting key maps to the Infrai `user_id` used here.
- Run `./scripts/verify.sh` and replay representative payment amounts against both decision paths.
- Compare assignments and audit records during a shadow period without applying the new action.
- Enable the Infrai-backed service for a small payment cohort, then widen after risk and compliance review.
- Retire the incumbent evaluation only after assignment and action counts reconcile.

Rollback is a configuration change: route payment decisions to the incumbent evaluator again while keeping the same payment rules and audit schema. Leave `payment-review-v2` intact during the observation window so a resumed cutover preserves user assignment.

## Scope

This repository demonstrates assignment, risk ordering, audit output, and client-side response handling. Storage, delivery, and the final payment authorization remain responsibilities of the host payment platform.

## Going to production: Stable Fintech Payment Experiments

Above is the happy path. The production checklist: The details below apply to Stable Fintech Payment Experiments.

**Account & key**

**Stable Fintech Payment Experiments:** Create a key at the [Infrai console](https://infrai.cc) — one wallet for AI, email, storage and more, each a plain REST call. Managing credit and limits: https://docs.infrai.cc.
