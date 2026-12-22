# Glyvia agent kit

## Start
1. Copy this folder into an empty Git repository.
2. Install skills (Node and Android CLI required), from the repo root:
```bash
npx impeccable install                         # UI/UX design
npx skills add supabase/agent-skills           # Supabase + Postgres/RLS
android init                                   # Android CLI skill
android skills list                            # check current names, then e.g.
android skills add testing-setup --project=.
android skills add edge-to-edge --project=.
android skills add navigation-3 --project=.
```
Review third-party skills before installing; they run with your agent's permissions.

3. Optional: export the mockup (Share > Export > PNG/HTML) into `design/mockup/`.
4. Run `/impeccable init` once; it should keep the existing PRODUCT.md and DESIGN.md.

## One new agent session per phase
```
Read AGENTS.md and docs/PROGRESS.md. Do Phase <N> only, following docs/phases/P<N>.md.
Show a short plan and wait for my approval. Stop at the phase gate.
```

## You provide
Android phones (Bian and Fer), the Accu-Chek Instant, a Supabase project, a Firebase project (push). Never paste the meter PIN or secret keys into chat or Git.
