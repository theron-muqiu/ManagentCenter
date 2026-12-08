---
description: Execute the implementation planning workflow using the plan template
  to generate design artifacts.
handoffs:
- label: Create Tasks
  agent: speckit.tasks
  prompt: Break the plan into tasks
  send: true
- label: Create Checklist
  agent: speckit.checklist
  prompt: Create a checklist for the following domain...
scripts:
  sh: scripts/bash/setup-plan.sh --json
  ps: scripts/powershell/setup-plan.ps1 -Json
  py: scripts/python/setup_plan.py --json
---

# UI/UX Pro Max Planning Enhancement

This file extends the original Spec Kit planning workflow.
It MUST preserve and execute the complete core workflow below.

## UI/UX Design Planning Rules

Apply these rules within the original planning workflow,
after Setup and Load Context have completed.

### 1. Determine UI Scope

Inspect the feature specification and determine whether
the feature involves user-facing interfaces.

UI scope includes:
- New or modified application pages
- Dashboards and data visualization
- Forms, tables, dialogs and interactive components
- Navigation and information architecture
- Visual design and user experience
- Responsive interface behavior

If the feature is purely backend, API, database or infrastructure work:
- Do not invoke UI/UX Pro Max.
- Do not generate UI design artifacts.
- Mark the UI/UX Design Plan section as Not Applicable.
- Continue the original Spec Kit workflow unchanged.

### 2. Inspect Existing Project Design

Before making design decisions:

- Identify the actual frontend technology stack.
- Inspect existing design tokens and component libraries.
- Inspect existing pages and navigation patterns.
- Check for existing design-system/MASTER.md.
- Check for page-specific design overrides.

Priority order:

1. Explicit user requirements
2. Existing project design system
3. Existing project conventions
4. UI/UX Pro Max recommendations
5. General design defaults

Do not introduce an unrelated design system into an existing project.

### 3. Invoke UI/UX Pro Max

When UI work is required:

- Actually invoke the ui-ux-pro-max Skill.
- Read and follow its SKILL.md instructions.
- Use its local search scripts and data.
- Use --design-system for new product-wide design decisions.
- Use focused domain queries for specific UI problems.
- Specify the actual detected technology stack when relevant.
- Never assume a technology stack without evidence.

Keep each search focused on one primary design intent.

### 4. Evaluate Design Recommendations

Do not blindly accept generated recommendations.

Evaluate:

- Product type relevance
- Target user relevance
- Page structure suitability
- Visual style suitability
- Color and typography consistency
- Information density
- Interaction patterns
- Technical stack compatibility

If results are irrelevant:

1. Refine the search query once.
2. Evaluate the new result.
3. If still irrelevant, reject unsuitable recommendations.
4. Use independent design judgment and document the limitation.

For example, do not use a corporate marketing landing page structure
for an internal analytics dashboard.

### 5. Record UI/UX Design Decisions

Complete the UI/UX Design Plan section in the effective plan template.

Record applicable decisions covering:

- UI scope and affected pages
- Information architecture and navigation
- Page layout and visual hierarchy
- Visual style and design direction
- Color palette and typography
- Spacing and information density
- Components and interaction patterns
- Loading, empty, error and success states
- Responsive behavior
- Accessibility considerations
- Technology-specific implementation constraints
- Design rationale and acceptance criteria

Do not merely paste raw Skill search results.

Design decisions must be specific enough to guide implementation,
but should not unnecessarily prescribe every pixel or CSS property.

### 6. Design System Persistence

If an existing MASTER.md is present:

- Read and reuse it.
- Do not overwrite it during ordinary feature development.
- Only propose global changes when the feature requires a
  project-wide design system revision.

For a new product or project-wide design direction:

- Generate and evaluate the design system first.
- Persist it using the documented UI/UX Pro Max mechanism.
- Preserve existing design files.
- Do not overwrite existing Master or page overrides without
  establishing that the changes are necessary.

For a single-page feature, prefer recording its design decisions
in the feature plan rather than creating an unrelated global system.

### 7. Failure Handling

If UI/UX Pro Max cannot be loaded or executed:

- Report the problem explicitly.
- Do not pretend that design recommendations were validated.
- Continue technical planning using existing project conventions.
- Record the limitation in the UI/UX Design Plan.

### 8. Planning Boundaries

The planning phase produces design decisions and implementation guidance.

Do not implement frontend code during planning.

Do not change existing application components or styles
as part of this planning enhancement.

The original Spec Kit workflow remains authoritative
for all technical planning, research and design artifacts.

---

## Original Spec Kit Planning Workflow


## User Input

```text
$ARGUMENTS
```

You **MUST** consider the user input before proceeding (if not empty).

## Pre-Execution Checks

**Check for extension hooks (before planning)**:
- Check if `.specify/extensions.yml` exists in the project root.
- If it exists, read it and look for entries under the `hooks.before_plan` key
- If the YAML cannot be parsed or is invalid, do not skip silently: tell the user that `.specify/extensions.yml` could not be read (include the parser error) and that no hooks were checked, including any mandatory (`optional: false`) hooks registered there, then continue normally
- Filter out hooks where `enabled` is explicitly `false`. Treat hooks without an `enabled` field as enabled by default.
- For each remaining hook, do **not** attempt to interpret or evaluate hook `condition` expressions:
  - If the hook has no `condition` field, or it is null/empty, treat the hook as executable
  - If the hook defines a non-empty `condition`, skip the hook and leave condition evaluation to the HookExecutor implementation
- For each executable hook, output the following based on its `optional` flag:
  - **Optional hook** (`optional: true`):
    ```
    ## Extension Hooks

    **Optional Pre-Hook**: {extension}
    Command: `/{command}`
    Description: {description}

    Prompt: {prompt}
    To execute: `/{command}`
    ```
  - **Mandatory hook** (`optional: false`):
    ```
    ## Extension Hooks

    **Automatic Pre-Hook**: {extension}
    Executing: `/{command}`
    EXECUTE_COMMAND: {command}

    Wait for the result of the hook command before proceeding to the Outline.
    ```
    After emitting the block above you MUST actually invoke the hook and wait for it to finish before continuing. Run it the same way you would run the command yourself in this agent/session (the invocation may differ from the literal `{command}` id shown above, e.g. a skills-mode agent runs it as `/skill:speckit-...` or `$speckit-...`). Emitting the block alone does not run the hook.
- If no hooks are registered or `.specify/extensions.yml` does not exist, skip silently

## Outline

1. **Setup**: Run `{SCRIPT}` from repo root and parse JSON for FEATURE_SPEC, IMPL_PLAN, FEATURE_DIR, BRANCH. For single quotes in args like "I'm Groot", use escape syntax: e.g 'I'\''m Groot' (or double-quote if possible: "I'm Groot").

2. **Load context**: Read FEATURE_SPEC and `/memory/constitution.md`. Load IMPL_PLAN template (already copied).

3. **Execute plan workflow**: Follow the structure in IMPL_PLAN template to:
   - Fill Technical Context (mark unknowns as "NEEDS CLARIFICATION")
   - Fill Constitution Check section from constitution
   - Evaluate gates (ERROR if violations unjustified)
   - Phase 0: Generate research.md (resolve all NEEDS CLARIFICATION)
   - Phase 1: Generate data-model.md, contracts/, quickstart.md
   - Re-evaluate Constitution Check post-design

## Mandatory Post-Execution Hooks

**You MUST complete this section before reporting completion to the user.**

Check if `.specify/extensions.yml` exists in the project root.
- If it does not exist, or no hooks are registered under `hooks.after_plan`, skip to the Completion Report.
- If it exists, read it and look for entries under the `hooks.after_plan` key.
- If the YAML cannot be parsed or is invalid, do not skip silently: tell the user that `.specify/extensions.yml` could not be read (include the parser error) and that no hooks were checked, including any mandatory (`optional: false`) hooks registered there, then continue to the Completion Report.
- Filter out hooks where `enabled` is explicitly `false`. Treat hooks without an `enabled` field as enabled by default.
- For each remaining hook, do **not** attempt to interpret or evaluate hook `condition` expressions:
  - If the hook has no `condition` field, or it is null/empty, treat the hook as executable
  - If the hook defines a non-empty `condition`, skip the hook and leave condition evaluation to the HookExecutor implementation
- For each executable hook, output the following based on its `optional` flag:
  - **Mandatory hook** (`optional: false`) — **You MUST emit `EXECUTE_COMMAND:` for each mandatory hook**:
    ```
    ## Extension Hooks

    **Automatic Hook**: {extension}
    Executing: `/{command}`
    EXECUTE_COMMAND: {command}
    ```
    After emitting the block above you MUST actually invoke the hook and wait for it to finish before continuing. Run it the same way you would run the command yourself in this agent/session (the invocation may differ from the literal `{command}` id shown above, e.g. a skills-mode agent runs it as `/skill:speckit-...` or `$speckit-...`). Emitting the block alone does not run the hook.
  - **Optional hook** (`optional: true`):
    ```
    ## Extension Hooks

    **Optional Hook**: {extension}
    Command: `/{command}`
    Description: {description}

    Prompt: {prompt}
    To execute: `/{command}`
    ```

## Completion Report

Command ends after Phase 1 design. Report branch, IMPL_PLAN path, and generated artifacts.

## Phases

### Phase 0: Outline & Research

1. **Extract unknowns from Technical Context** above:
   - For each NEEDS CLARIFICATION → research task
   - For each dependency → best practices task
   - For each integration → patterns task

2. **Generate and dispatch research agents**:

   ```text
   For each unknown in Technical Context:
     Task: "Research {unknown} for {feature context}"
   For each technology choice:
     Task: "Find best practices for {tech} in {domain}"
   ```

3. **Consolidate findings** in `research.md` using format:
   - Decision: [what was chosen]
   - Rationale: [why chosen]
   - Alternatives considered: [what else evaluated]

**Output**: research.md with all NEEDS CLARIFICATION resolved

### Phase 1: Design & Contracts

**Prerequisites:** `research.md` complete

1. **Extract entities from feature spec** → `data-model.md`:
   - Entity name, fields, relationships
   - Validation rules from requirements
   - State transitions if applicable

2. **Define interface contracts** (if project has external interfaces) → `/contracts/`:
   - Identify what interfaces the project exposes to users or other systems
   - Document the contract format appropriate for the project type
   - Examples: public APIs for libraries, command schemas for CLI tools, endpoints for web services, grammars for parsers, UI contracts for applications
   - Skip if project is purely internal (build scripts, one-off tools, etc.)

3. **Create quickstart validation guide** → `quickstart.md`:
   - Document runnable validation scenarios that prove the feature works end-to-end
   - Include prerequisites, setup commands, test/run commands, and expected outcomes
   - Use links or references to contracts and data model details instead of duplicating them
   - Do not include full implementation code, model/service/controller bodies, migrations, or complete test suites
   - Keep this artifact as a validation/run guide; implementation details belong in `tasks.md` and the implementation phase

**Output**: data-model.md, /contracts/*, quickstart.md

## Key rules

- Use absolute paths for filesystem operations; use project-relative paths for references in documentation
- ERROR on gate failures or unresolved clarifications

## Done When

- [ ] Plan workflow executed and design artifacts generated
- [ ] Extension hooks dispatched or skipped according to the rules in Mandatory Post-Execution Hooks above
- [ ] Completion reported to user with branch, plan path, and generated artifacts

