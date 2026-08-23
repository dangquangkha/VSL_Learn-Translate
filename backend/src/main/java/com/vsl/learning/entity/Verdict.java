package com.vsl.learning.entity;

// EARS[FR-008-14, FR-008-31]: Score band backend recomputes from `score` — never trusts a
// client-supplied verdict.
public enum Verdict {
    PASS,
    NEAR,
    FAIL
}
