# Project memory

## Product intent & audience

- Android app "Standing From The Edge": edge-gesture/overlay tool with Shizuku support, pie menus, and AI features.
- User works across multiple GitHub-hosted projects and wants fixes directed by them per project.

## Brand personality & voice

- Bilingual English/Arabic communication expected; user may explain fixes in Arabic — respond in the user's language.

## Visual design & UX direction

- (Nothing inferred yet.)

## Decisions, constraints & rationale

- The authoritative workspace files are the source of truth for fixes; the assistant cannot browse GitHub — user must ensure the local project matches or paste/describe needed changes.

## Open questions & assumptions

- Assumption: the workspace project is the one the user wants fixed first.
- Unknown: which specific fixes/issues the user wants addressed; which GitHub projects are involved.