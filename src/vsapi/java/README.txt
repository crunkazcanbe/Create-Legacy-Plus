Compile-only API stubs for Rifted Valkyrium 2.0.0 (Valkyrien Skies 1 fork, MIT, modid "valkyrienskies").
The real jar is compiled for Java 25 (class version 69) so javac 8 cannot read it; these stubs copy only the
signatures our aeronautics package calls. They are NOT packed into the mod jar - the real classes come from
the Rifted Valkyrium jar at runtime. Keep every signature identical to the real one (javap -cp riftedvalkyrium.jar).

Also here: li/cil/oc/api (OpenComputers 1.8.9 API: SimpleComponent, Callback, Context, Arguments subset) for the Create:
Aerodyne computer components - checked against OpenComputers-MC1.12.2-1.8.9a with javap. Used behind @Optional.
