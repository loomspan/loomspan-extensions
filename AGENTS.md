# Loomspan Extensions repository guidance

Start with the [extension index](README.md#choose-an-extension) and the affected
pack's README. Check current behavior against its implementation, tests and
examples. When work comes from a roadmap, follow its handoff requirements.
Read the Framework checkout's `AGENTS.md` for its public API
and content-fidelity policies when integrating with it.

Keep implementation, tests, examples, and release documentation owned by the relevant
extension. The root POM is an aggregator, not a shared release parent.

For scaffold-only changes, run `mvn validate` at the root and directly against each
changed extension POM. Implementation work must add meaningful repository-local
checks as specified by its owning ticket. A successful descriptor validation is not
evidence that the executor or consuming example works.
