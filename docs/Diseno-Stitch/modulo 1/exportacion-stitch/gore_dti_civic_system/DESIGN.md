---
name: GORE DTI Civic System
colors:
  surface: '#f8f9ff'
  surface-dim: '#cbdbf5'
  surface-bright: '#f8f9ff'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#eff4ff'
  surface-container: '#e5eeff'
  surface-container-high: '#dce9ff'
  surface-container-highest: '#d3e4fe'
  on-surface: '#0b1c30'
  on-surface-variant: '#44474e'
  inverse-surface: '#213145'
  inverse-on-surface: '#eaf1ff'
  outline: '#74777f'
  outline-variant: '#c4c6cf'
  surface-tint: '#485f83'
  primary: '#00142f'
  on-primary: '#ffffff'
  primary-container: '#0f294a'
  on-primary-container: '#7a91b7'
  inverse-primary: '#b0c8f1'
  secondary: '#0051d5'
  on-secondary: '#ffffff'
  secondary-container: '#316bf3'
  on-secondary-container: '#fefcff'
  tertiary: '#00190e'
  on-tertiary: '#ffffff'
  tertiary-container: '#00301f'
  on-tertiary-container: '#24a375'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#d5e3ff'
  primary-fixed-dim: '#b0c8f1'
  on-primary-fixed: '#001b3b'
  on-primary-fixed-variant: '#30476a'
  secondary-fixed: '#dbe1ff'
  secondary-fixed-dim: '#b4c5ff'
  on-secondary-fixed: '#00174b'
  on-secondary-fixed-variant: '#003ea8'
  tertiary-fixed: '#85f8c4'
  tertiary-fixed-dim: '#68dba9'
  on-tertiary-fixed: '#002114'
  on-tertiary-fixed-variant: '#005137'
  background: '#f8f9ff'
  on-background: '#0b1c30'
  surface-variant: '#d3e4fe'
typography:
  display-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 32px
    fontWeight: '700'
    lineHeight: 40px
    letterSpacing: -0.02em
  display-lg-mobile:
    fontFamily: Plus Jakarta Sans
    fontSize: 26px
    fontWeight: '700'
    lineHeight: 34px
    letterSpacing: -0.015em
  headline-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 24px
    fontWeight: '600'
    lineHeight: 32px
    letterSpacing: -0.01em
  headline-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 20px
    fontWeight: '600'
    lineHeight: 28px
    letterSpacing: -0.01em
  headline-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 16px
    fontWeight: '600'
    lineHeight: 24px
  body-lg:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
  body-md:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  body-sm:
    fontFamily: Inter
    fontSize: 13px
    fontWeight: '400'
    lineHeight: 18px
  label-md:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '600'
    lineHeight: 16px
    letterSpacing: 0.02em
  label-sm:
    fontFamily: Inter
    fontSize: 11px
    fontWeight: '600'
    lineHeight: 14px
    letterSpacing: 0.04em
  caption:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
  code:
    fontFamily: JetBrains Mono
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1rem
  gutter-lg: 1.5rem
  margin: 1rem
  margin-md: 1.5rem
  margin-lg: 2rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 0.75rem
  space-lg: 1.25rem
  space-xl: 2rem
---

## Brand & Style

The design system establishes an institutional, contemporary aesthetic tailored for the Departamento de Tecnologías de la Información del Gobierno Regional de La Araucanía. It balances public sector authority with modern administrative agility, drawing inspiration from high-efficiency civic frameworks like gov.uk and modern Chilean public service portals.

### Persona & Atmosphere
- **Target Audience:** Internal technical staff (Personal DTI), operational administrators, interns (Practicantes), and regional civil servants requiring high-throughput data management and technical task monitoring.
- **Emotional Response:** Legibility, procedural confidence, institutional stability, and zero visual friction.
- **Design Style:** Institutional Modernism. Characterized by crisp boundaries, deliberate cold-neutral surfaces, controlled micro-interactions, flat layered geometry over decorative skeuomorphism, and immediate visual status confirmation.

## Colors

The palette is engineered for prolonged operational use in civic-technical backoffices, maximizing accessibility and cognitive ergonomics.

### Core Hierarchy
- **Primary Institutional (`#0F294A`):** The definitive civic tone. Used for top navigational banners, primary authority indicators, high-level headers, and high-impact structural anchors. A secondary deep variant (`#1E427B`) serves for secondary navigation blocks and pressed structural states.
- **Action & Accent (`#2563EB`, fallback `#1D5BD8`):** The primary interaction hue. Applied strictly to interactive elements: affirmative buttons, active pagination tabs, selection focus rings, and active navigational items.
- **Neutral Palette:** Cold architectural slates.
  - Surface base: `#F8FAFC` (Canvas background)
  - Surface raised/container: `#FFFFFF` (Cards, panels, modal overlays)
  - Surface subtle: `#F1F5F9` (Table zebra striping, disabled controls, section wells)
  - Border standard: `#E2E8F0` (Structural dividing lines, cards)
  - Border strong: `#CBD5E1` (Input boundaries, table headers)
  - Text high-contrast: `#0F172A` (Headings, primary values)
  - Text secondary: `#334155` (Body copy, table data)
  - Text muted: `#64748B` (Labels, metadata, placeholders)

### Status & Feedback
- **Success / Active (`#059669` base, `#D1FAE5` surface, `#065F46` text):** Deployed for enabled assets, completed ticket resolutions, and online micro-services.
- **Warning / Pending (`#D97706` base, `#FEF3C7` surface, `#92400E` text):** Indicates technical reviews, pending maintenance, and cautionary system metrics.
- **Danger / Critical (`#DC2626` base, `#FEE2E2` surface, `#991B1B` text):** Signals authorization failures, locked users, critical DTI incidents, or deletion triggers.
- **Neutral / Draft (`#475569` base, `#F1F5F9` surface, `#334155` text):** Inactive services, archived items, and unassigned work orders.

## Typography

Typography prioritizes legibility in tabular comparisons, multi-column administrative screens, and nested audit panels.

### Font Pairings & Roles
- **Display & Headlines (Plus Jakarta Sans):** Selected for high structural crispness and welcoming authority. It provides institutional weight without appearing bureaucratic or rigid.
- **Body & Data Labels (Inter):** Utilized for all reading passages, interface forms, and tables due to its optical optimization at small point sizes (12px–14px) and unambiguous glyphs.
- **Monospace (JetBrains Mono):** Reserved for system IPs, MAC addresses, ticket hashes, inventory codes, and server parameters.

### Implementation Rules
- Form field labels must always use `label-md` with `text-secondary` (`#334155`).
- Table column headers must strictly render in `label-sm`, uppercase with `letterSpacing: 0.04em` in muted slate (`#64748B`).
- Avoid font weights above 700 to maintain institutional refinement.

## Layout & Spacing

The system adopts a fluid-first grid paradigm designed for operational data density on desktop displays while gracefully collapsing for field-support devices.

### Layout System
- **Main Desktop Framework:** Fluid 12-column grid bound to a max-width of `1600px` for ultra-wide administrative dashboards. Column gutters standard at `1.5rem` (`gutter-lg`).
- **Sidebar & Shell:** Fixed left-hand navigation rail (collapsible between `64px` icon-only and `240px` expanded) docked below a fixed `64px` institutional top masthead.
- **Responsive Breakpoints:**
  - `sm` (640px): Single-column stacks, mobile sub-header navigation, margins set to `1rem`.
  - `md` (768px): 6-column fluid layout, table horizontal scrolling activated.
  - `lg` (1024px): 12-column standard administrative layout with collapsible side drawer.
  - `xl` (1280px+): Fully expanded operational dashboard with persistent contextual filters.

### Spacing Rhythm
Spacing is compact to preserve vertical density. Default data entry rows use `space-sm` (8px) vertical padding, while card interiors standardize on `space-lg` (20px). Section gutters scale in multiples of 4px.

## Elevation & Depth

To avoid visual fatigue during continuous 8-hour administrative workflows, elevation relies heavily on precise 1px borders and surface-tonal contrasts rather than deep drop shadows.

### Elevation Levels
- **Level 0 (Canvas):** `#F8FAFC`. Zero elevation, non-interactive ground.
- **Level 1 (Cards, Data Panels, Form Shells):** `#FFFFFF` fill with a `1px solid #E2E8F0` border. Ambient shadow: `0 1px 2px 0 rgba(15, 23, 42, 0.04)`.
- **Level 2 (Hover States, Active Cards, Dropdowns):** `#FFFFFF` fill with `1px solid #CBD5E1` border. Ambient shadow: `0 4px 6px -1px rgba(15, 23, 42, 0.07), 0 2px 4px -2px rgba(15, 23, 42, 0.05)`.
- **Level 3 (Modals, Confirmation Drawers):** `#FFFFFF` fill with `1px solid #94A3B8` border. Ambient shadow: `0 20px 25px -5px rgba(15, 23, 42, 0.1), 0 8px 10px -6px rgba(15, 23, 42, 0.06)`. Backdrops feature a solid 40% opacity overlay of institutional navy (`#0F294A` with 40% opacity).

## Shapes

The geometric vernacular uses disciplined, functional curves that project modern digital governance without straying into casual consumer aesthetics.

### Radii Hierarchy
- **Standard Corners (0.5rem / 8px):** The foundational radius for text fields, buttons, card enclosures, select menus, and alerts.
- **Large Containers (1rem / 16px):** Modals, major interface segments, and dashboard stat clusters.
- **Full Radius (9999px / Pill):** Exclusively allocated to status indicators, user role pills, count badges, and quick-filter pills.

## Components

### Header & Masthead
- **Shell Structure:** `64px` height, background `#0F294A` with bottom border `1px solid #1E427B`.
- **Institutional Branding:** Left side contains the official GORE La Araucanía insignia with a vertical divider (`1px solid #334E68`) followed by "DTI - Departamento de Tecnologías de la Información" in crisp white text.
- **Role Identity Badges:** A prominent pill tag situated beside the profile menu.
  - *Personal DTI:* Background `#1E427B`, text `#FFFFFF`, border `1px solid #2563EB`.
  - *Practicante:* Background `#F1F5F9`, text `#0F294A`, border `1px solid #CBD5E1`.

### Buttons
- **Primary:** Background `#2563EB`, text `#FFFFFF`, radius `8px`, height `36px` (compact) or `40px` (standard). Hover: `#1D4ED8`. Focus: `0 0 0 3px rgba(37, 99, 235, 0.35)`.
- **Secondary / Neutral:** Background `#FFFFFF`, text `#334155`, border `1px solid #CBD5E1`. Hover: `#F1F5F9`.
- **Destructive:** Background `#DC2626`, text `#FFFFFF`. Hover: `#B91C1C`. Focus: `0 0 0 3px rgba(220, 38, 38, 0.35)`.
- **Ghost / Utility:** Background transparent, text `#475569`. Hover: `#F1F5F9`.

### Form Fields & Inputs
- **Base Input:** Height `38px`, background `#FFFFFF`, border `1px solid #CBD5E1`, radius `8px`, font size `14px`, text `#0F172A`.
- **Focus State:** Border color `#2563EB`, outer outline `0 0 0 3px rgba(37, 99, 235, 0.20)`.
- **Error State:** Border color `#DC2626`, outline `0 0 0 3px rgba(220, 38, 38, 0.20)`. Helper message displays below input in `12px` font with `#DC2626`.

### Badges & Status Pills
- Pill-shaped (`roundedness: 3` / 9999px), vertical padding `2px`, horizontal padding `10px`, font size `11px`, font weight `600`.
- **Success (Habilitado / Activo):** Background `#D1FAE5`, text `#065F46`, left-aligned `6px` status dot `#059669`.
- **Warning (Pendiente / Revisión):** Background `#FEF3C7`, text `#92400E`, left-aligned `6px` status dot `#D97706`.
- **Danger (Bloqueado / Error):** Background `#FEE2E2`, text `#991B1B`, left-aligned `6px` status dot `#DC2626`.
- **Inactive (Neutro):** Background `#F1F5F9`, text `#475569`, left-aligned `6px` status dot `#64748B`.

### Tables (Data Grid)
- Dense administrative layout with fixed headers.
- **Header Row:** Background `#F8FAFC`, border bottom `2px solid #E2E8F0`, padding `10px 16px`, text transform `uppercase`, font size `11px`, color `#64748B`.
- **Body Rows:** Alternating background transparent and `#FAFAFA`, border bottom `1px solid #F1F5F9`, padding `12px 16px`, text color `#334155`.
- **Hover Row:** Background `#F1F5F9`.

### Cards & Panels
- Background `#FFFFFF`, border `1px solid #E2E8F0`, border-radius `8px`, padding `20px`.
- Card headers feature an integrated lower border `1px solid #F1F5F9` separating title actions from card contents.