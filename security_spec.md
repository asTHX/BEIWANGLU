# Security Specification (Payload-First Security TDD)

## 1. Data Invariants
1. **Strict Multi-User Isolation**: Every memo (`/users/{userId}/memos/{memoId}`) and custom category (`/users/{userId}/categories/{categoryId}`) is strictly owned by `userId`. Only an authenticated user with `request.auth.uid == userId` may read, list, create, update, or delete records under their path.
2. **Identity & Immutable Fields**: `userId` and `createdAt` are immortal fields on every document. They must be set to `request.auth.uid` and `FieldValue.serverTimestamp()` (validated via `<= request.time`) upon creation and cannot be mutated during updates.
3. **Bounded Payloads**: Every string field enforces strict minimum and maximum character limits to prevent resource exhaustion (Denial of Wallet), and all document IDs must match `^[a-zA-Z0-9_\-]+$` with length `<= 128`.

## 2. The "Dirty Dozen" Payloads
1. **Unauthenticated Read/Write**: `auth = null` attempting `get` or `create` on `/users/alice_123/memos/memo_1`. (Rejected by `isSignedIn()`)
2. **Cross-User Read/List**: `auth.uid = "alice_123"` attempting `list` or `get` on `/users/bob_456/memos`. (Rejected by `request.auth.uid == userId`)
3. **Cross-User Spoofed Payload**: `auth.uid = "alice_123"` writing to `/users/alice_123/memos/memo_1` with `userId: "bob_456"`. (Rejected by `data.userId == request.auth.uid`)
4. **Shadow/Ghost Field Injection**: Adding `"isAdmin": true` or `"isVerified": true` to a memo creation or update payload. (Rejected by `keys().hasOnly(...)` and `affectedKeys().hasOnly(...)`)
5. **Missing Required Field**: Creating a memo omitting `title` or `createdAt`. (Rejected by `keys().hasAll(...)` and `isValidMemo`)
6. **Oversized String (Resource Poisoning)**: Setting `title` to a 500-character string (limit 200) or `plainContent` > 10,000 chars. (Rejected by `.size() <= 200`)
7. **Invalid Type Injection (Value Poisoning)**: Setting `deadlineMillis` to `"tomorrow"` (string instead of int) or `isCompleted` to `123`. (Rejected by `isValidMemo`)
8. **Future Timestamp Forgery**: Setting `createdAt` or `updatedAt` to a timestamp in the future (`> request.time`). (Rejected by `<= request.time`)
9. **Immortal Field Mutation (Update Gap)**: Updating `createdAt` or `userId` on an existing memo. (Rejected by `incoming().createdAt == existing().createdAt` and `affectedKeys().hasOnly(...)`)
10. **Path ID Poisoning**: Creating a document with an invalid ID containing spaces or special characters or exceeding 128 chars. (Rejected by `isValidId(memoId)`)
11. **Negative Deadline/Priority Out of Bounds**: Setting `deadlineMillis: -100` or `priority: 99`. (Rejected by `deadlineMillis >= 0` and `priority >= 0 && priority <= 3`)
12. **Unauthorized Cross-User Delete**: `auth.uid = "bob_456"` attempting to delete `/users/alice_123/memos/memo_1`. (Rejected by `request.auth.uid == userId`)
