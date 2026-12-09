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
- Check for `frontend/design-system/managent-center/MASTER.md`.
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

{CORE_TEMPLATE}
