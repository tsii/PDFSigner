# T0a fixture hash log (OW-27) — cross-JVM invocation evidence

One row per independent JVM invocation of `GenerateFixtures`. All rows produced by
the same generator revision must carry identical hashes (byte-deterministic output;
see also `fixtures/out/sha256sum`).

| run (UTC) | pid | JVM | multipage.pdf | form.pdf | font-declared.pdf | font-undeclared.pdf | curved-text.pdf |
|---|---|---|---|---|---|---|---|
| 2026-11-29T23:43:29.790083Z | 1833332 | OpenJDK 64-Bit Server VM 17.0.20.1 | fce01545e58e2cd1a18c3e48463554ec4e022a816d0d2949ef5e4e0e37ad1da3 | 64b1b1c296a6c2b6ebbd26560be2206ba39b994c5e6e924244e9a3acfe2a4656 | 599effa5b4771fbb530b4eeac8f00019afc50069ce279077cf225bcf7219fad7 | f5d5517e49e03b692a657276e0a72adfecb256c94fd4754121b4c85e23fee290 | a9d89dc6319aa2ab26dd4617d3e7296127993bd4090a00bd98bb912fd35af50d |
| 2026-11-29T23:43:34.261167814Z | 1833585 | OpenJDK 64-Bit Server VM 17.0.20.1 | fce01545e58e2cd1a18c3e48463554ec4e022a816d0d2949ef5e4e0e37ad1da3 | 64b1b1c296a6c2b6ebbd26560be2206ba39b994c5e6e924244e9a3acfe2a4656 | 599effa5b4771fbb530b4eeac8f00019afc50069ce279077cf225bcf7219fad7 | f5d5517e49e03b692a657276e0a72adfecb256c94fd4754121b4c85e23fee290 | a9d89dc6319aa2ab26dd4617d3e7296127993bd4090a00bd98bb912fd35af50d |
| 2026-11-29T23:50:51.097191908Z | 1843730 | OpenJDK 64-Bit Server VM 17.0.20.1 | fce01545e58e2cd1a18c3e48463554ec4e022a816d0d2949ef5e4e0e37ad1da3 | 64b1b1c296a6c2b6ebbd26560be2206ba39b994c5e6e924244e9a3acfe2a4656 | 599effa5b4771fbb530b4eeac8f00019afc50069ce279077cf225bcf7219fad7 | f5d5517e49e03b692a657276e0a72adfecb256c94fd4754121b4c85e23fee290 | a9d89dc6319aa2ab26dd4617d3e7296127993bd4090a00bd98bb912fd35af50d |
