# privacy

Consent, "Download my data" and "Delete my account".

- **Contract:** `Privacy`.
- **Table:** none. The consent dates are in the user row.
- **Needs:** `account`. It doesn't know which module keeps which data: it asks every `PersonalData`.
- **Rules that must stay:** nobody registers without accepting the terms. An account is deleted 30 days after the request, and the user can stop it until then. If one deletion fails, the others still run.
- **To replace it:** delete the classes, keep `Privacy`, and write until `AccountIT` is green. One test there looks for a deleted person in every table, also in new ones.
- **Weak:** the legal text is a draft, and a lawyer must read it. Complaints stay after a deletion.
