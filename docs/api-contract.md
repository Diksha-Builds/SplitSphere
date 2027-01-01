# SplitSphere — REST API Contract (v2.0)

> **Status:** Frozen for Phase 0 — Shared Source of Truth for Developer 1 (Frontend) & Developer 2 (Backend)  
> **Base URL (Same-Origin WAR on Tomcat 10.1):** `/splitsphere/api/v1`  
> **Content-Type:** `application/json; charset=UTF-8` (except proof upload `multipart/form-data` and proof streaming)  
> **Authentication:** Server-side `HttpSession` (`JSESSIONID` cookie, `HttpOnly`, `SameSite=Lax`)  
> **CORS:** Not required (frontend and backend are served from the same Tomcat origin)  
> **Currency:** INR (`₹`), all amounts serialized with 2 decimal places (`BigDecimal` on backend)

---

## Standard Response Envelope

### Success Response
```json
{
  "success": true,
  "message": "Human-readable status message",
  "data": {},
  "errors": []
}
```

### Error Response
```json
{
  "success": false,
  "message": "Validation failed",
  "data": null,
  "errors": [
    {
      "field": "allocations",
      "code": "OVER_ALLOCATION",
      "message": "Allocated amount exceeds remaining open balance for split 41."
    }
  ]
}
```

### Standard HTTP Status Codes
| Code | Usage |
| :--- | :--- |
| `200 OK` | Successful fetch, update, transition, or delete |
| `201 Created` | Resource created (user, household, expense, settlement, invitation, proof) |
| `400 Bad Request` | Validation error, malformed JSON, invalid file type/size, sum mismatch |
| `401 Unauthorized` | Missing or expired session |
| `403 Forbidden` | Authenticated user lacks required role/ownership (e.g., non-payee verifying proof, member editing admin setting) |
| `404 Not Found` | Resource does not exist within authorized scope |
| `409 Conflict` | Business-rule conflict (already in household, `ADMIN_TRANSFER_REQUIRED`, `UNSETTLED_DUES`, verified/pending allocation lock, over-allocation, duplicate email) |
| `500 Internal Server Error` | Unexpected server error (sanitized message; no stack trace leaked) |

---

## Enumerations

- **Household Role:** `ADMIN`, `MEMBER`
- **Membership Status:** `ACTIVE`, `LEFT`, `REMOVED`
- **Expense Category (9 defaults):** `GROCERIES`, `ELECTRICITY`, `INTERNET`, `RENT`, `GAS`, `WATER`, `CLEANING`, `MAINTENANCE`, `OTHER`
- **Expense Type:** `REGULAR`, `ADJUSTMENT`
- **Split Module:** `M2_STANDARD`, `M3_FAIRNESS`
- **Split Method:**
  - M2: `EQUAL`, `EXACT`, `PERCENTAGE`, `SHARE`
  - M3: `DAYS_STAYED`, `CUSTOM_USAGE`
- **Settlement & Allocation Status:** `AWAITING_PROOF`, `PENDING`, `VERIFIED`, `REJECTED`, `CANCELLED`
- **Allocation Role:** `DIRECT`, `DEBTOR_OFFSET`, `CREDITOR_OFFSET`
- **Payment Method:** `UPI`, `BANK_TRANSFER`, `CASH`, `OTHER`
- **Proof Review Status:** `PENDING`, `VERIFIED`, `REJECTED`
- **Notification Type:** `EXPENSE_ADDED`, `BUDGET_EXCEEDED`, `SETTLEMENT_PENDING`, `SETTLEMENT_VERIFIED`, `SETTLEMENT_REJECTED`, `ADMIN_TRANSFERRED`
- **Activity Entity Type:** `HOUSEHOLD`, `MEMBER`, `INVITATION`, `EXPENSE`, `ADJUSTMENT`, `SETTLEMENT`, `ALLOCATION`, `PAYMENT_PROOF`, `BUDGET`

---

## 1. Authentication (`/auth`)

| Method | Endpoint | Access | Request Body | Success Response `data` |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/auth/register` | Public | `{ fullName, email, phone?, password }` | `201`: `{ userId, fullName, email, activeHousehold: null }` |
| `POST` | `/auth/login` | Public | `{ email, password }` | `200`: `{ userId, fullName, email, activeHousehold: { householdId, householdName, role } \| null }` |
| `POST` | `/auth/logout` | Auth | *(none)* | `200`: `null` |
| `GET` | `/auth/me` | Auth | *(none)* | `200`: `{ userId, fullName, email, phone, activeHousehold, pastHouseholds: [...] }` |
| `PUT` | `/auth/me` | Auth | `{ fullName, email, phone? }` | `200`: updated `AuthUserResponse` (`409` on duplicate email) |
| `GET` | `/auth/preferences` | Auth | *(none)* | `200`: `{ expenseUpdates, settlementReminders, budgetAlerts }` |
| `PUT` | `/auth/preferences` | Auth | `{ expenseUpdates, settlementReminders, budgetAlerts }` | `200`: saved preferences persisted in `user_preferences` |

---

## 2. M1 — Household Management, Invitations & Admin Transfer (`/households`)

| Method | Endpoint | Access | Request / Query | Success Response `data` |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/households` | Auth (no active household) | `{ householdName, address? }` | `201`: `{ householdId, householdName, address, currencyCode: "INR", myRole: "ADMIN" }` |
| `POST` | `/households/join` | Auth (no active household) | `{ inviteCode }` | `200`: `{ householdId, householdName, myRole: "MEMBER" }` |
| `GET` | `/households/{householdId}` | Active Member | Path param | `200`: `{ householdId, householdName, address, currencyCode, createdBy, memberCount, myRole, isActive }` |
| `PUT` | `/households/{householdId}` | `ADMIN` | `{ householdName, address? }` | `200`: updated household object |
| `GET` | `/households/{householdId}/members` | Active or Former Member (RO) | Path param | `200`: `[{ memberId, userId, fullName, email, role, status, joinedAt, leftAt, userOwes, owedToUser, netBalance, pendingSettlementCount, isSettled }]` |
| `POST` | `/households/{householdId}/members` | `ADMIN` | `{ email }` | `201`: added member object (`409` if already active elsewhere) |
| `POST` | `/households/{householdId}/transfer-admin` | `ADMIN` | `{ newAdminUserId }` | `200`: `{ previousAdminUserId, newAdminUserId }` |
| `DELETE` | `/households/{householdId}/members/{userId}` | `ADMIN` (cannot target `ADMIN`) | Path param | `200`: `{ userId, status: "REMOVED" }` (`409` if unsettled dues/pending allocations) |
| `POST` | `/households/{householdId}/leave` | Active Member | *(none)* | `200`: `{ userId, status: "LEFT", householdArchived: boolean }` (`409 ADMIN_TRANSFER_REQUIRED` or `409 UNSETTLED_DUES`) |
| `POST` | `/households/{householdId}/invitations` | `ADMIN` | `{ maxUses?, expiresInDays? }` (default 7 days) | `201`: `{ invitationId, inviteCode, isActive, maxUses, usedCount, expiresAt }` |
| `GET` | `/households/{householdId}/invitations` | `ADMIN` | Path param | `200`: array of invitation objects |
| `PATCH` | `/households/{householdId}/invitations/{invitationId}/revoke` | `ADMIN` | Path param | `200`: `{ invitationId, isActive: false }` |

---

## 3. M2 & M3 — Fairness Criteria, Expenses, Splits & Adjustments

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/households/{householdId}/fairness-criteria` | Active Member | List active `DAYS_STAYED` & `CUSTOM_USAGE` criteria |
| `POST` | `/households/{householdId}/fairness-criteria` | Active Member | Create criterion `{ criterionType, criterionName, unitLabel, description? }` |
| `POST` | `/households/{householdId}/expenses/preview-split` | Active Member | Dry-run calculation for M2 or M3 without writing to DB |
| `POST` | `/households/{householdId}/expenses` | Active Member | Create M2 standard expense (`EQUAL`, `EXACT`, `PERCENTAGE`, `SHARE`) |
| `POST` | `/households/{householdId}/expenses/fairness` | Active Member | Create M3 fairness expense (`DAYS_STAYED`, `CUSTOM_USAGE`) |
| `GET` | `/households/{householdId}/expenses` | Active or Former Member (RO up to `left_at`) | Query: `month`, `year`, `category`, `splitModule`, `paidBy`, `includeDeleted`, `page`, `size` (each item includes `paidByName`, `createdBy`, `createdByName`, `expenseType`, `referenceExpenseId`, `criterionName`, `unitLabel`, `splits`) |
| `GET` | `/households/{householdId}/expenses/{expenseId}` | Active Member | Full detail incl. per-split `verifiedAllocated`, `unverifiedAllocated`, `remainingDue`, `canEdit`, `canDelete`, `lockReason`, and linked `adjustments` |
| `PUT` | `/households/{householdId}/expenses/{expenseId}` | Creator Only | `409` if any split has `VERIFIED`, `PENDING`, or `AWAITING_PROOF` allocation |
| `DELETE` | `/households/{householdId}/expenses/{expenseId}` | Creator Only | Soft-delete; `409` if any split has `VERIFIED`, `PENDING`, or `AWAITING_PROOF` allocation |
| `POST` | `/households/{householdId}/expenses/{expenseId}/adjustments` | Creator Only | Create linked `ADJUSTMENT` expense (attributed to original expense's month) |

### Sample Request — Create M2 Expense (`POST /households/1/expenses`)
```json
{
  "description": "Monthly Groceries",
  "category": "GROCERIES",
  "totalAmount": 1500.00,
  "paidBy": 1,
  "expenseDate": "2026-12-20",
  "splitMethod": "PERCENTAGE",
  "notes": "DMart bill",
  "participants": [
    { "userId": 1, "inputValue": 50.0 },
    { "userId": 2, "inputValue": 25.0 },
    { "userId": 3, "inputValue": 25.0 }
  ]
}
```

### Sample Request — Create M3 Fairness Expense (`POST /households/1/expenses/fairness`)
```json
{
  "description": "Electricity Bill",
  "category": "ELECTRICITY",
  "totalAmount": 2400.00,
  "paidBy": 2,
  "expenseDate": "2026-12-21",
  "splitMethod": "CUSTOM_USAGE",
  "criterionId": 2,
  "notes": "Sub-meter units",
  "participants": [
    { "userId": 1, "inputValue": 120 },
    { "userId": 2, "inputValue": 80 },
    { "userId": 3, "inputValue": 40 }
  ]
}
```

### Sample Response — Create Expense (`201 Created`)
```json
{
  "success": true,
  "message": "Expense recorded successfully.",
  "data": {
    "expenseId": 14,
    "expenseType": "REGULAR",
    "splitModule": "M3_FAIRNESS",
    "splitMethod": "CUSTOM_USAGE",
    "totalAmount": 2400.00,
    "splits": [
      { "splitId": 41, "userId": 1, "fullName": "Diksha", "inputValue": 120, "shareAmount": 1200.00, "settlementFlag": "UNSETTLED" },
      { "splitId": 42, "userId": 2, "fullName": "Alisha", "inputValue": 80, "shareAmount": 800.00, "settlementFlag": "SELF_PAID" },
      { "splitId": 43, "userId": 3, "fullName": "Rohan", "inputValue": 40, "shareAmount": 400.00, "settlementFlag": "UNSETTLED" }
    ],
    "budgetStatus": {
      "budgetAmount": 15000.00,
      "totalSpent": 15600.00,
      "exceeded": true,
      "budgetAlertTriggered": true
    }
  },
  "errors": []
}
```

---

## 4. M4 — Obligations, Settlements & Split-Level Allocations

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/households/{householdId}/obligations` | Active Member | Dynamically computed split-level open obligations & pairwise summary (no `balances` table) |
| `GET` | `/households/{householdId}/settlements` | Active Member | List settlements (`status`, `payerId`, `payeeId`, `page`, `size`) with nested `allocations` & latest proof status |
| `GET` | `/households/{householdId}/settlements/{settlementId}` | Active Member | Full detail: settlement, `allocations`, and complete proof version history |
| `POST` | `/households/{householdId}/settlements` | Payer (`payerId == sessionUserId`) | Creates settlement (`AWAITING_PROOF`) + `settlement_allocations` atomically |
| `POST` | `/households/{householdId}/settlements/{settlementId}/cancel` | Payer Only | Cancels `AWAITING_PROOF` settlement & releases reserved allocations |
| `POST` | `/households/{householdId}/settlements/{settlementId}/verify` | **Payee Only** | Transitions settlement & allocations → `VERIFIED`, marks proof verified, notifies payer |
| `POST` | `/households/{householdId}/settlements/{settlementId}/reject` | **Payee Only** | Body `{ reviewNote }` (required) → transitions settlement & allocations → `REJECTED`, keeps history, notifies payer |

### Sample Response — `GET /households/1/obligations`
```json
{
  "success": true,
  "message": "Obligations computed dynamically.",
  "data": {
    "openSplits": [
      {
        "splitId": 41,
        "expenseId": 14,
        "description": "Electricity Bill",
        "expenseDate": "2026-12-21",
        "debtorUserId": 1,
        "debtorName": "Diksha",
        "creditorUserId": 2,
        "creditorName": "Alisha",
        "originalShare": 1200.00,
        "verifiedAllocated": 400.00,
        "unverifiedAllocated": 200.00,
        "remainingAvailableToAllocate": 600.00,
        "officialOutstanding": 800.00
      }
    ],
    "pairwiseSummary": [
      {
        "fromUserId": 1,
        "fromName": "Diksha",
        "toUserId": 2,
        "toName": "Alisha",
        "verifiedOutstanding": 800.00,
        "pendingVerification": 200.00
      }
    ]
  },
  "errors": []
}
```

### Sample Request — `POST /households/1/settlements`
```json
{
  "payeeId": 2,
  "amount": 600.00,
  "paymentMethod": "UPI",
  "transactionRef": "UTR6348291042",
  "paidDate": "2026-12-22",
  "sourceType": "MANUAL",
  "payerNotes": "Partial settlement",
  "allocations": [
    { "splitId": 41, "allocationRole": "DIRECT", "allocatedAmount": 400.00 },
    { "splitId": 45, "allocationRole": "DIRECT", "allocatedAmount": 200.00 }
  ]
}
```

---

## 5. M5 — Transaction Optimization (Read-Only Heuristic Recommendations)

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/households/{householdId}/optimization` | Active Member | Computes net balances using `BigDecimal`, verifies zero-sum invariant, runs Greedy Min-Cash-Flow (`PriorityQueue`), returns suggested transfers + proposed `allocations` |

### Sample Response — `GET /households/1/optimization`
```json
{
  "success": true,
  "message": "Optimization suggestions computed.",
  "data": {
    "algorithm": "GREEDY_MIN_CASH_FLOW_MAX_HEAP",
    "zeroSumVerified": true,
    "rawTransactionCount": 4,
    "optimizedTransactionCount": 2,
    "transactionsSaved": 2,
    "heuristicNote": "Greedy PriorityQueue heuristic runs in O(n log n) and guarantees at most n - 1 transfers, though exact global minimum is NP-hard and not guaranteed in all cases.",
    "rawTransfers": [],
    "optimizedTransfers": [
      {
        "fromUserId": 3,
        "fromName": "Rohan",
        "toUserId": 1,
        "toName": "Diksha",
        "suggestedAmount": 500.00,
        "suggestedAllocations": [
          { "splitId": 52, "allocationRole": "DEBTOR_OFFSET", "allocatedAmount": 500.00 },
          { "splitId": 48, "allocationRole": "CREDITOR_OFFSET", "allocatedAmount": 500.00 }
        ]
      }
    ]
  },
  "errors": []
}
```

---

## 6. M6 — Payment Proofs

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/settlements/{settlementId}/proofs` | **Payer Only** | `multipart/form-data`, field `proofFile` (`JPG`/`JPEG`/`PNG`/`PDF`, max 5 MB). Allowed when settlement is `AWAITING_PROOF` or `REJECTED`. Transitions settlement & allocations → `PENDING`, inserts `version_no + 1`, notifies payee. |
| `GET` | `/settlements/{settlementId}/proofs` | **Payer & Payee Only** | Returns all proof versions and review statuses (preserves rejected proofs) |
| `GET` | `/proofs/{proofId}/file` | **Payer & Payee Only** | Streams binary file with `X-Content-Type-Options: nosniff`; optional `?download=true` |

---

## 7. M7 — Monthly Budgets & Chart.js Aggregations

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `PUT` | `/households/{householdId}/budgets/{year}/{month}` | `ADMIN` | Body: `{ budgetAmount }` → upsert budget & evaluate `exceeded_event_active` |
| `GET` | `/households/{householdId}/budgets/{year}/{month}` | Active Member | Returns limit, `totalSpent` (incl. adjustments attributed to original month), `remainingAmount`, `exceededAmount`, `utilizationPercent`, `isExceeded` |
| `GET` | `/households/{householdId}/budgets/{year}/{month}/charts` | Active Member | Pre-aggregated arrays for Chart.js: `budgetVsActual`, `categoryBreakdown` (all 9 categories), `monthlyTrend` (last 6 months) |

---

## 8. M8 — In-App Notifications

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/notifications` | Auth | Paginated feed (`unreadOnly`, `type`, `page`, `size`) |
| `GET` | `/notifications/unread-count` | Auth | `{ unreadCount: 3 }` |
| `PATCH` | `/notifications/{notificationId}/read` | Recipient Only | Marks one notification read |
| `PATCH` | `/notifications/read-all` | Auth | Marks all logged-in user notifications read |

---

## 9. M9 — Validation & Activity History

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/households/{householdId}/history` | Active Member | Paginated audit trail (`entityType`, `actorId`, `from`, `to`, `q`, `page`, `size`) |
