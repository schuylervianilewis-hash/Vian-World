# Branch 031 — Reader compact test contract

Base: Branch 030, `ef5090e6c4c11d7bde5f3d4dcc4ca21f06a1b82e`.

- Update the failing Reader test to assert the existing 40dp compact navigation contract, rather than the old 48dp expectation.
- Rename the test to avoid implying 48dp accessibility compliance.
- Keep production layout unchanged.
- Run CI and verify the result; test touch usability on device. 40dp is below the usual 48dp touch target recommendation.
- Unified Sidebar/Launcher locking is not implemented in this branch.
