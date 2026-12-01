# android-action

Re-resolves target nodes, executes confirmed actions, observes and verifies results.

`LaunchableAppCatalog` queries launcher activities using scoped package visibility; no `QUERY_ALL_PACKAGES`. Exact installed name/package or known alias resolves directly; ambiguous/partial names require selection. Catalog data stays local. OpenApp respects exclusion policy and verifies the foreground package.
