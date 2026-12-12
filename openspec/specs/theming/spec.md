# theming Specification

## Purpose
The visual token system behind every screen: one catalogue of role-named colours the whole interface refers to,
a light and a dark value for each of those roles, and the rules that keep a control from ever naming a colour of
its own — so re-theming the application is a change of values, never a change of components.

## Requirements

### Requirement: Name every colour by the role it plays

The application SHALL define its colours as a single catalogue of role-named looked-up colours declared on the
scene's root, and every styled element SHALL refer to a role from that catalogue.

A role is named for the job it does — background, surface, border, text, muted text, primary action, navigation
background, navigation foreground, focus ring, and the four status roles — never for the colour it currently
holds.

The application SHALL NOT set any visual style on an individual element from code, and SHALL NOT write a colour
value anywhere except inside a value block of this catalogue.

**Source:** FR-THEME-1, FR-THEME-9, `docs/README.md#retired-specification-ids`. In plain words: a component says "paint me with the primary-action colour", never "paint me `#a58075`". That one
discipline is what makes the second theme a list of values rather than a second copy of every screen, and it is
also what a conformance test can actually check — you can look a role up on the root and compare it, you cannot
look up a colour somebody typed into a component.

#### Scenario: A role resolves to its catalogue value

- **WHEN** the primary-action role is looked up on the scene root while the light values are in force
- **THEN** it resolves to `#a58075`

#### Scenario: A role is named for its job, not its hue

- **WHEN** the catalogue is read
- **THEN** it contains a role named for the primary action and a role named for the app background
- **AND** it contains no role whose name is a colour name such as `cognac`, `sand`, `slate` or `charcoal`, except
  the four brand anchors that every other role is derived from

#### Scenario: No element carries a colour of its own

- **WHEN** the interface's styling is read
- **THEN** no colour value appears outside a value block of the catalogue
- **AND** no element has a style applied to it individually from code

### Requirement: Carry the whole published catalogue, not a subset of it

The catalogue SHALL carry **every** role published by
the token catalogue and the status colours of the retired specification (`docs/README.md#retired-specification-ids`) — 32 roles from the first and
12 from the second, 44 in total — under the published role names.

A role that the reference rendering declares and the catalogue omits is a defect, as is a role the catalogue
invents that the reference rendering does not declare.

**Source:** FR-THEME-1, FR-THEME-2 (the `:root[data-theme="light"]` and
`:root[data-theme="dark"]` blocks, 44 declarations each, identical in name), `docs/README.md#retired-specification-ids`. In plain words: an incomplete catalogue does not fail — it quietly forces the next screen to invent a role,
which is a hard-coded colour wearing a role name. Fixing the count here, where it can be counted, is what stops
that: the number is 44, the names are published, and a screen that needs a forty-fifth is telling you the
reference rendering changed.

#### Scenario: The catalogue declares every published role

- **WHEN** the catalogue's role names are compared with the 44 declarations of the reference rendering's light
  block
- **THEN** the two sets are identical, with no role in only one

#### Scenario: The catalogue count is exact

- **WHEN** the catalogue's roles are counted
- **THEN** there are exactly 44, of which 12 are the status roles

### Requirement: Carry a light and a dark value for every role

The application SHALL supply exactly two value blocks for the one catalogue — light and dark — and every role
SHALL have a value in both. Switching the theme SHALL swap the block in force and change nothing else: no role is
added, removed or renamed, and no element is restyled.

**Source:** FR-THEME-2, FR-THEME-6, FR-THEME-7, FR-THEME-8, `docs/README.md#retired-specification-ids`. In plain words: the two themes are the same interface with different numbers. A role that exists in one block and
not the other is the defect this requirement exists to prevent, because it shows up as an invisible control in
exactly one theme and nowhere in any test that only ever renders the other one.

#### Scenario: Every role is defined in both blocks

- **WHEN** the light block and the dark block are compared
- **THEN** they define the same set of role names, with no role present in only one

#### Scenario: The app background differs between the blocks

- **WHEN** the app-background role is looked up under the light values
- **THEN** it resolves to `#f4f1ea`
- **WHEN** the same role is looked up under the dark values
- **THEN** it resolves to `#283237`

#### Scenario: Switching the theme restyles nothing

- **WHEN** the theme is switched from light to dark
- **THEN** every element keeps the same role references it had before
- **AND** only the resolved values change

### Requirement: Express the three elevation roles as an effect rather than a colour

The three elevation roles — `shadow-sm`, `shadow` and `shadow-lg` — SHALL be expressed as a drop-shadow effect
declared on a named style class, carrying the published colour, blur radius and vertical offset of that role for
the block in force.

These three roles SHALL NOT be declared as looked-up colours, and the obligation that every role resolves as a
colour on the scene's root SHALL NOT apply to them.

Each of the three SHALL carry a light and a dark value, exactly as every other role does.

**Source:** FR-THEME-1, FR-THEME-2, design
decision D10, `docs/README.md#retired-specification-ids`. In plain words: the published catalogue writes these three as `0 3px 10px rgba(58,74,82,.12)` — an offset, a
blur and a colour — which is a web shadow, not a colour. A looked-up colour cannot hold it: declared as one and
referenced from a colour property, the value is silently dropped and the element renders with nothing at all,
which is worse than an error because nothing reports it. The interface therefore names a style class per
elevation and puts a real drop-shadow effect on it, and the "every role resolves" check is stated to skip these
three rather than being quietly wrong about them.

#### Scenario: An elevation role applies a real shadow

- **WHEN** an element carrying the default-elevation style class is rendered under the light values
- **THEN** it carries a drop-shadow effect whose colour is `rgba(58,74,82,.12)`, whose blur radius is `10` and
  whose vertical offset is `3`

#### Scenario: The elevation roles change with the block

- **WHEN** the same element is rendered under the dark values
- **THEN** its drop-shadow effect carries the dark block's own colour, blur radius and offset rather than the
  light block's

#### Scenario: The elevation roles are exempt from the colour check

- **WHEN** every catalogued role is looked up as a colour on the scene's root
- **THEN** the 41 colour roles all resolve
- **AND** `shadow-sm`, `shadow` and `shadow-lg` are not looked up as colours at all

### Requirement: Carry the four status roles in three shades each

The application SHALL provide a success, a warning, a danger and an information role, and each SHALL carry three
values — a foreground, a soft background and a border — so a status is expressed the same way wherever it
appears.

**Source:** FR-THEME-10, `docs/README.md#retired-specification-ids`. In plain words: "this went wrong" has to look the same on a chip, a banner and a toast, or a person learns the
colour three times. Three shades per status is what lets a filled badge and an outlined banner both read as the
same severity.

#### Scenario: The danger role carries its three shades

- **WHEN** the danger foreground, background and border are looked up under the light values
- **THEN** they resolve to `#b0574c`, `#f7e4df` and `#e4b6ad`

#### Scenario: A status reads the same in both themes

- **WHEN** the success foreground is looked up under the light values
- **THEN** it resolves to `#5f8a6b`
- **WHEN** it is looked up under the dark values
- **THEN** it resolves to `#7faa8a`, a distinct value rather than the light one reused

### Requirement: Follow the operating system's colour scheme on first display

WHEN the window is first shown and no theme has been chosen, the application SHALL apply the value block matching the operating system's current colour scheme, or the light block IF the system reports no preference. WHEN a theme has been chosen and stored, that choice SHALL win over the operating system's scheme on every later launch.

**Source**: FR-THEME-3, FR-SETTINGS-04, `docs/README.md#retired-specification-ids`. In plain words: somebody on a dark desktop should not be flashed a white window the first time, and somebody who picked a theme should not have it overruled by the desktop afterwards. Light is the fallback because it is the theme the mockup is drawn in.

#### Scenario: A dark desktop opens a dark window

- **WHEN** the operating system reports a dark colour scheme, nothing is stored, and the window is first shown
- **THEN** the dark block is in force and the app background resolves to `#283237`

#### Scenario: No stated preference falls back to light

- **WHEN** the operating system reports no colour-scheme preference, nothing is stored, and the window is first shown
- **THEN** the light block is in force and the app background resolves to `#f4f1ea`

#### Scenario: A stored choice beats the desktop

- **WHEN** light was chosen and stored, and the operating system reports dark at the next launch
- **THEN** the light block is in force

### Requirement: Let a person change the theme in two places

The application SHALL offer a two-state control in the window's title bar that moves directly between light and dark, and a three-way choice in the appearance settings between light, dark and following the operating system. WHEN either control is used, the application SHALL apply the new block at once, without a restart, and SHALL store the choice so that every later launch applies it.

**Source**: FR-SETTINGS-04, `docs/README.md#retired-specification-ids`. In plain words: the title-bar control is the one you reach for when the room's light changes; the settings choice is where you say "just follow my desktop". Both are remembered now, because the application keeps its settings on this computer; until a choice is made, the desktop decides.

#### Scenario: The title-bar control flips the theme

- **WHEN** the light block is in force and the title-bar theme control is activated
- **THEN** the dark block is in force and the app background resolves to `#283237`

#### Scenario: The settings choice follows the desktop

- **WHEN** the appearance setting is set to follow the operating system, and the operating system reports light
- **THEN** the light block is in force

#### Scenario: A theme choice survives a restart

- **WHEN** the theme is set to dark, the application is closed, and it is launched again on a machine whose operating system reports light
- **THEN** the dark block is in force and the app background resolves to `#283237`

#### Scenario: A theme choice does not survive a restart

- **WHEN** the theme was stored as dark, but at the next launch the stored settings cannot be read and are replaced by empty ones, and the operating system reports light
- **THEN** the stored choice is gone and the light block is in force, because the operating system's scheme decides again

#### Scenario: Following the desktop is remembered too

- **WHEN** the theme was set to follow the operating system, the application is closed, and the desktop is switched to dark before the next launch
- **THEN** the dark block is in force on that launch

### Requirement: Show every state in one of six colours, with an icon and a word

The application SHALL show every state marker, chip and badge as an icon plus a word, in one colour per meaning: grey for waiting, queued or idle; blue for working; green for done; amber for needs you or slow; red for failed or unreachable; sand for kept as is. A colour SHALL mean the same thing on every screen and SHALL take its value from the existing status roles.

**Source**: FR-THEME-10, theme G (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: a person learns the six colours once and they hold on a list row, a chip in the title bar and a banner. The word and the icon are always there too, so the state never depends on telling two colours apart.

#### Scenario: A queued segment is grey and says "waiting"

- **WHEN** a segment that has not been sent to the model yet is listed
- **THEN** its marker is grey and reads `waiting`
- **AND** the word `translating…` is never used for it

#### Scenario: The model at work is blue

- **WHEN** a call is being answered
- **THEN** its marker is blue with the word `translating…`, and the AI-model chip in the title bar is blue with `Model answering`

#### Scenario: A failure is red

- **WHEN** the AI model cannot be reached
- **THEN** the chip is red with `Cannot reach Ollama`, using the danger role, which resolves to `#b0574c` under the light values

#### Scenario: A kept segment is sand, a finished one is green

- **WHEN** a segment is kept as is, and another is translated
- **THEN** the first shows a sand marker with `kept as is` and the second a green marker with `translated`, which resolves to `#5f8a6b` under the light values

### Requirement: Underline every link and colour it for reading

The application SHALL underline every link and paint it with the information foreground role, which SHALL reach a contrast of at least 4.5 to 1 on every surface it appears on, in both the light and the dark block.

**Source**: theme G (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: colour alone must not say "this is a link", and the colour chosen must be readable on the white cards and on a selected row. The existing information role already passes, so no new colour is added.

#### Scenario: A link is underlined

- **WHEN** the link `Show them` on the Already-in-projects line is displayed
- **THEN** it is underlined and painted with the information foreground role

#### Scenario: The weakest surface still passes

- **WHEN** the information foreground is measured against every surface it appears on, in both blocks
- **THEN** the lowest contrast found is at least 4.5 to 1 (4.60 on a selected row) in both the light and the dark block

### Requirement: Mark the selected choice of a segmented control with a bar

The application SHALL mark the selected segment of a segmented control with a 2-pixel bar in the strong-text role as well as its fill, because the fill alone differs from its neighbours by only 1.24 to 1.

**Source**: theme G (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: the chosen option of Fast · Balanced · Max must be visible to someone who cannot tell the two fills apart. A bar in the primary colour would reach only 2.86 to 1, so the strong-text role is used.

#### Scenario: The chosen quality shows a bar

- **WHEN** the quality choice shows `Balanced` selected
- **THEN** the `Balanced` segment carries a 2-pixel bar in the strong-text role and its neighbours `Fast` and `Max` carry none

### Requirement: Keep a scrollbar's thumb distinguishable from its track

The application SHALL paint a scrollbar's thumb with a contrast of at least 3 to 1 against its track in both the light and the dark block, in the navigation column as well as in the content.

**Source**: theme G (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: a scrollbar that is always shown is useless if the thumb fades into the track, so its colours are held to the same 3 to 1 as other control edges.

#### Scenario: The thumb passes in both themes

- **WHEN** the thumb and the track are measured in the content and in the navigation column, in the light block and in the dark block
- **THEN** each of the four pairs reaches at least 3 to 1

### Requirement: Always show which segment of a segmented control is chosen

WHEN a segmented control is shown for a setting that has a value, the application SHALL show that value's segment as selected from the first moment the control is visible, in both themes, whether the value was stored, is a default, or was set before the control was laid out.

**Source**: `research/ui-audit-settings.md#defects` (S-01). In plain words: on Settings › Automation both segmented controls showed no selection at all while the title bar said "Balanced · Unattended", so the tab read as "nothing is set".

#### Scenario: Automation shows its defaults

- **WHEN** Settings › Automation is opened on a fresh data folder
- **THEN** "When to stop and ask you" shows `Unattended` selected and "Quality new books start at" shows "By the AI model" selected (the default the `settings` capability's "Let new books take their quality from the AI model" states), each with the selected fill and the 2-pixel bar

#### Scenario: A stored choice is shown after a restart

- **WHEN** `Max` was chosen as the default quality, the application is restarted and Automation is opened
- **THEN** `Max` is the selected segment

### Requirement: Draw every fold with the one flat fold look

Every fold (a titled section that opens and closes) SHALL be drawn as a flat card with the surface background, the hairline border, the card radius and a muted arrow, and its keyboard focus SHALL be the standard focus ring around the title with no effect on the arrow. No fold SHALL keep the toolkit's default gradient title bar.

**Source**: `research/ui-audit-workflow.md#defects` (W-01, W-34), `research/ui-audit-shell-dialogs.md#defects` (D-01). In plain words: "How progress is counted" was the one control that looked as if it came from another program — a grey gradient bar with a hard frame — on Translating and in every progress dialog, in both themes.

#### Scenario: How progress is counted is flat

- **WHEN** Translating is shown, in the light theme and in the dark theme
- **THEN** the title bar of "How progress is counted" has the surface colour of the card it stands in and no gradient, like "About this book"

#### Scenario: A focused fold keeps a crisp arrow

- **WHEN** "Prompt context" is opened and has the keyboard focus
- **THEN** its arrow has the same size and no shadow, as on the unfocused fold beside it, and the focus ring is drawn around the title

### Requirement: Draw a banner's mark from the icon set, centred on its first line

Every banner SHALL draw its mark with the icon set the navigation uses — one icon per tone: information, warning, success, failure — vertically centred on the first line of its text, SHALL set only a short title in bold, and SHALL put no more than 6 pixels between its title, its text and its action row.

**Source**: `research/ui-audit-workflow.md#defects` (W-33), `research/ui-audit-shell-dialogs.md#defects` (D-05, D-06), `research/ui-audit-settings.md#defects` (S-17). In plain words: the information mark was a small serif "i" hanging 6 pixels above its line on some banners and a circled "i" on others, and a banner of two short lines and a button was 120 pixels tall because of 35-pixel gaps.

#### Scenario: One information mark

- **WHEN** the Export information banner, the provider form's engine offer and the keep-awake note are shown
- **THEN** all three carry the same information icon

#### Scenario: The mark sits on the first line

- **WHEN** the banner "Welcome back — 74 of 142 segments are done." is shown
- **THEN** the vertical centre of its icon is within 1 pixel of the vertical centre of that line

#### Scenario: A compact banner

- **WHEN** the welcome-back banner shows a title, one sentence and one button at 1440 pixels of window width
- **THEN** it is at most 96 pixels high

### Requirement: Keep edges and locked values readable in both themes

In the light and the dark theme alike, the edge of a red outlined button, of a field in error and of an unselected radio button SHALL reach a contrast of at least 3 to 1 against the surface it stands on, and the text of a locked (disabled) choice box that states a fact SHALL reach at least 4.5 to 1.

**Source**: `research/ui-audit-settings.md#dark-theme`, `research/ui-audit-settings.md#defects` (S-14), `research/ui-audit-workflow.md#dark-theme`. In plain words: in dark the border of "Delete…" almost vanished, unselected radio buttons were a dark ring on a dark card, a field in error had a paler edge than a normal field, and the locked languages on the Book Brief — the two facts that card exists to show — were barely readable.

#### Scenario: Delete… in dark

- **WHEN** Settings › Providers is shown in the dark theme
- **THEN** the border of `Delete…` reaches at least 3 to 1 against the card

#### Scenario: A field in error

- **WHEN** the provider's Address field is in error in the light theme
- **THEN** its border reaches at least 3 to 1 against the card and is not paler than the border of a field without an error

#### Scenario: Locked languages in dark

- **WHEN** the Book Brief of a project with decided segments is shown in the dark theme
- **THEN** `English` and `Ukrainian` in the locked language boxes reach at least 4.5 to 1 against their field
