# Legal Content Review Register

All customer-facing legal/policy content lives in `apps/customer-web/src/content/legal.js`.
Every document below is **DRAFT — BUSINESS REVIEW REQUIRED** and must not be treated as approved.

| Document | Route | Status | Last updated | Effective date |
|---|---|---|---|---|
| Privacy Policy | /privacy-policy | DRAFT — BUSINESS REVIEW REQUIRED | 2026-11-30 | [to be set on approval] |
| Terms & Conditions | /terms | DRAFT — BUSINESS REVIEW REQUIRED | 2026-11-30 | [to be set on approval] |
| Delivery Policy | /delivery-policy | DRAFT — BUSINESS REVIEW REQUIRED | 2026-11-30 | [to be set on approval] |
| Cancellation Policy | /cancellation-policy | DRAFT — BUSINESS REVIEW REQUIRED | 2026-11-30 | [to be set on approval] |
| Refund Policy | /refund-policy | DRAFT — BUSINESS REVIEW REQUIRED — legal review needed for DPDP/consumer-law wording | 2026-11-30 | [to be set on approval] |
| FAQ | /faq | DRAFT — BUSINESS REVIEW REQUIRED | 2026-11-30 | n/a |
| About Us | /about | DRAFT — BUSINESS REVIEW REQUIRED | 2026-11-30 | n/a |
| Contact Us | /contact | DRAFT — BUSINESS REVIEW REQUIRED | 2026-11-30 | n/a |

## Unconfirmed business information (placeholders in content)

- Support email address
- Support phone / WhatsApp number
- Registered business address
- GSTIN / FSSAI registration numbers (not present anywhere in the repo)
- Refund processing timeline (marked `[Refund processing timeline — business to confirm]`)
- Exact delivery fees / minimum order values (vary per outlet config — described generically)
- Legal entity name for contracts

## Verified facts used in content

- Bengaluru, Karnataka, India; outlets: HSR Layout, Devarachikkanahalli, Mangammanapalya
- ~5 km serviceability per outlet, validated per address/pincode
- Categories: fruits, vegetables, flowers, sprouts/microgreens, masala items
- Payments: Razorpay online + COD; payment verification is server-side
- Single-outlet orders; no silent outlet switching; server-authoritative price/stock
- Auth: phone/email OTP; DPDP consent tracking exists (`consent_records`)
- Account deletion: `DELETE /users/me` marks account DELETED; legal records retained

## Approval workflow

Statuses: DRAFT → BUSINESS REVIEW REQUIRED → LEGAL REVIEW REQUIRED → APPROVED FOR PUBLICATION.
Only a human approver may set APPROVED FOR PUBLICATION and fill the effective date.
Do not publish pages as final until placeholders above are resolved.
