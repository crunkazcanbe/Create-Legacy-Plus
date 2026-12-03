# Third-party licenses in Create Legacy+

| Part | Upstream | License | What is used here |
|---|---|---|---|
| Create Legacy (base) | [Siepert123/create-legacy](https://github.com/Siepert123/create-legacy) (Melon Studios) | MIT (`../LICENSE`) | the whole 1.12.2 base mod |
| Create | [Creators-of-Create/Create](https://github.com/Creators-of-Create/Create) by simibubi & the Create team | MIT | game design and logic, via Create Legacy |
| Create: Bits 'n' Bobs | [Create-Bits-n-Bobs](https://github.com/Aztech-Modding/Create-Bits-n-Bobs) | MIT (as published on Modrinth) | logic ported, all art our own |
| Create: New Age | [Antarctic Gardens / create-new-age](https://github.com/Antarctic-Gardens/create-new-age) | BSD-3-Clause (`Create-New-Age-LICENSE.txt`, also in the jar under `licenses/`) | code + assets ported |
| Create: Loconautics | Create-Loconautics by Lycoris | code MIT / art ARR (`Create-Loconautics-LICENSE.txt`) | code + data ported, all art redrawn |
| Create Aeronautics (Simulated Project) | Creators-of-Aeronautics/Simulated-Project | code MIT / assets ARR (`Create-Aeronautics-LICENSE.md`) | logic ported, all art redrawn; Sable (PolyForm Shield) NOT used |
| Clockwork | [ValkyrienSkies/Clockwork](https://github.com/ValkyrienSkies/Clockwork) | code Apache-2.0 / assets ARR (`Clockwork-LICENSE-Apache-2.0.txt`, `Clockwork-NOTICE.txt`, also in the jar under `META-INF/clockwork/`) | code ported to Java/1.12, all art our own |
| Kelvin (gas simulation) | [ValkyrienSkies/Kelvin](https://github.com/ValkyrienSkies/Kelvin) | Apache-2.0 (same text as `Clockwork-LICENSE-Apache-2.0.txt`) | gas network logic ported to Java/1.12 (Clockwork gas features) |
| Create: Aerodyne Propulsion | our own | MIT | own code, models, textures, sounds |

The "All Rights Reserved" art of Loconautics, Aeronautics and Clockwork is **not** included: every texture and model
for those modules was drawn from scratch (generators in `tools/`).
