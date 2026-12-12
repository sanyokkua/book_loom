# The old UI mockup

`ui-mockup.html` is the HTML drawing the window was first built from. It is kept here because one test reads it:
`ThemeTokenCatalogueTest` checks that `theme.css` declares the same colour roles as the mockup's light theme block
(`modules/ui/build.gradle.kts` passes the file's path to the test).

The mockup no longer describes the window. Screens were changed after it was drawn — rows and a model chooser it shows
were removed. For what the window does, read the specs under `openspec/specs/` and the user guide in `docs/guide/`;
for colours and sizes, read `modules/ui/src/main/resources/ua/bookloom/ui/theme.css`.

Open it in a browser to see the original design. Do not update it to match the window.
