# Changelog

## [7.0.0](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.8.1...v7.0.0) (2026-12-02)


### ⚠ BREAKING CHANGES

* Remove legacy CLI and default new Go CLI ([#276](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/276))

### Features

* name the Octopus project beside each release link ([#310](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/310)) ([9e28d51](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/9e28d51c712ba08bde11663da7a7317642fa9528))
* Remove legacy CLI and default new Go CLI ([#276](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/276)) ([5315b59](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/5315b592f59fd71b7a2290b41f386e5cfb497cc4))
* show releases a chain's builds created on the chain build ([#309](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/309)) ([e48cbed](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/e48cbede2e379279ff3881acac5e57d4dcbd07b1))
* show the created release on the build Overview tab ([#307](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/307)) ([c105e84](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/c105e84984f42296821db3f80314f3ebbf228bd2))


### Bug Fixes

* mark agents on an OS without a bundled Go CLI as incompatible ([#299](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/299)) ([ff4c26d](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/ff4c26dbd9cb4c67a20c253e2f7d76ffc853f988))
* open the build log block each step closes, and keep CLI output lines apart ([#298](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/298)) ([36fac11](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/36fac11d066ed29e9da8cf97e53a4dc6963d5401))
* require an Octopus space instead of falling back to Default ([#287](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/287)) ([b95c949](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/b95c9491b8bb2e191027e7cb1b142ebfcc54ff9a))
* space the Overview release link from the section below it ([#308](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/308)) ([c4c4b9b](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/c4c4b9bf1ca8361770fcdf4cf8b622a5114dbd42))

## [6.8.1](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.8.0...v6.8.1) (2026-10-27)


### Bug Fixes

* bump the bundled Go CLI to 2.31.1 ([#292](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/292)) ([d75468e](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/d75468e459301cf29f0538ff9bb9e4669c3e5074))
* bundle the Go CLI for amd64 and arm64 on every OS ([#283](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/283)) ([c794df4](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/c794df4db9cc23bf0b987038851cc48cf73afd35))
* fail a Go CLI deploy step whose release number is latest or empty ([#285](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/285)) ([3afe988](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/3afe98816914971a510910bd2bbb6c0fef98274b))
* fail build information steps cleanly when gathering data fails ([#278](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/278)) ([95fae04](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/95fae0497de1243e279195eb762cdf5d3a752a7b))
* honour a false cancel-on-timeout ([#277](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/277)) ([d3e3f7b](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/d3e3f7b35412c9b7ac1c6061ea4091f2d5e599a7))
* mask the API key and OIDC token in the logged login command ([#281](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/281)) ([4e4c0fc](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/4e4c0fc1d6b8ba0d2579e39253d0284fe5e72f62))
* pass the wait timeout to the Go CLI in seconds ([#284](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/284)) ([0dc0932](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/0dc0932c5a673b6e84e15f483a78b56aea538091))
* stop a step's CLI commands after any non-zero exit ([#279](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/279)) ([a59380a](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/a59380a35637a5bffeb4e23c256f7eecc402c03d))

## [6.8.0](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.7.2...v6.8.0) (2026-10-19)


### Features

* exchange an OIDC ID token for an Octopus access token ([#268](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/268)) ([ba53b8d](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/ba53b8d19aff49df64e7168927d907f7fd72811b))
* link to the release a Create release step makes ([#245](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/245)) ([4c7dac4](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/4c7dac41e7600aa24b58d7970b1ce00b971a8212))
* list an Octopus server's spaces for a connection with a stored API key ([#262](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/262)) ([b48078e](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/b48078e890f62d00be9679d0aa0982b4b0b95213))
* list spaces for a connection that authenticates with OIDC ([#265](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/265)) ([0632c0a](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/0632c0a40093337e170aa6a248aef2e2e32e7119))
* list spaces for a connection whose API key is held in a parameter ([#264](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/264)) ([a8a2390](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/a8a23902b8d91e8aa348691e8db0f008067f68cf))
* show the release a build created on the build page ([#246](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/246)) ([731511d](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/731511d5ecc8cb75f0b13e2a3a6e6d8b4cb27b4d))
* store a space id and prefer it over the space name ([#261](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/261)) ([b0760b2](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/b0760b281494890454e0c6cedfceca77191ee32d))
* suggest a connection's spaces in the space field and store the chosen id ([#263](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/263)) ([b60d353](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/b60d353a6383450e2e80f0d5d9678e7a21a5109b))
* Support promote release in new CLI ([#270](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/270)) ([6c333e4](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/6c333e4efc5233112b8ee4818ba75377b2617639))


### Bug Fixes

* log every failure to list an Octopus server's spaces ([#266](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/266)) ([fe7fb3b](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/fe7fb3b8b31d2e4c16a18eb799ec058bd29ca039))
* stop suggesting spaces once a connection's settings are edited ([#271](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/271)) ([b853ffc](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/b853ffc0514f45f9e8bb385cc95884d3978111ab))

## [6.7.2](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.7.1...v6.7.2) (2026-08-31)


### Bug Fixes

* drop additional command line arguments the step sets for itself ([85831c4](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/85831c4d677af363143076f55bd7596dab58d55d))

## [6.7.1](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.7.0...v6.7.1) (2026-08-20)


### Bug Fixes

* --variable silently ignored on Create release steps that do not deploy ([c867e8c](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/c867e8c1ea54f7976fa077037e9e8c8026a1b9a1)), closes [#204](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/204)
* accept --variable when the deploy target is a legacy --deployTo argument ([aad9e49](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/aad9e49c633d90c47e84d4b30c83a2a2a8764df6))
* additional command line arguments dropped by argument filtering ([15b5e59](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/15b5e591df2b598dd4df1206401ab7a4786e7c67))
* keep -v off the release create command ([6859d67](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/6859d670a165b24a4c3f1be57fda7aa0e21d6b19))

## [6.7.0](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.6.0...v6.7.0) (2026-08-20)


### Features

* add Run runbook step ([c4a70af](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/c4a70af7257a21ab6e9bb729cee8ab109cd50f40)), closes [#178](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/178)


### Bug Fixes

* include every commit in build information ([32e47dc](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/32e47dc9a4b4a7b802d3724b2fced69f49267e34)), closes [#168](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/168)
* keep the commits already read when a page fails ([a01c22e](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/a01c22e587e1501abf75a3ea51981f2184388c28))
* retry a page of changes before settling for a partial list ([685382e](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/685382efc657d8e02d90ce7c455b64d04c5f83f9))

## [6.6.0](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.5.1...v6.6.0) (2026-08-12)


### Features

* allow branch override in build information ([#217](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/217)) ([3d015e7](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/3d015e710b4736778a69fecdcee878125822796b))

## [6.5.1](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.5.0...v6.5.1) (2026-08-06)


### Bug Fixes

* new Octopus CLI extraction failing on windows agents ([#215](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/215)) ([0421c68](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/0421c686322e32b15e5156a034c9c66a6a42c337))

## [6.5.0](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.4.2...v6.5.0) (2026-07-03)


### Features

* Allow specification of API Key source (inline, parameter, or oidc plugin) ([#205](https://github.com/OctopusDeploy/Octopus-TeamCity/pull/205)) ([401a10d](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/401a10d2562ec2feca405726512be5dbad9a3dde))
* Warn when OIDC build feature is missing or misconfigured ([#209](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/209)) ([5880907](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/588090775e8697ec161b2accac436f800408fa77))


### Bug Fixes

* Remove stored inline creds on save when a connection is selected ([#207](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/207)) ([567ca26](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/567ca26c8df79b4542a4c11d859e610a06def671))

## [6.4.2](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.4.1...v6.4.2) (2026-06-17)


### Bug Fixes

* include --waitfordeployment when a deployment timeout is set ([#195](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/195)) ([7eadb2c](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/7eadb2cac3d6071f752c2e646d9a9d5865847407))

## [6.4.1](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.4.0...v6.4.1) (2026-06-16)


### Bug Fixes

* Update Log4j to 2.25.4 ([#193](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/193)) ([c6e7643](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/c6e7643e1190a61ba613b8f38f9ae421529dfd16))

## [6.4.0](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.3.0...v6.4.0) (2026-06-11)


### Features

* Add support for TeamCity Connections ([#198](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/198)) ([878b7b8](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/878b7b82b23f71493141dcba000322c1d5698cce))

## [6.3.0](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.2.0...v6.3.0) (2026-05-19)


### Features

* Update teamcity-plugin.xml to allow plugin to load on secondary node ([#191](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/191)) ([ba3a4d0](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/ba3a4d01708d96bbdc675f9da68af53cc428783a))


### Bug Fixes

* classify Octopus Cloud maintenance response as transient ([#189](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/189)) ([ce36099](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/ce36099ef36f18913bc72acf652d235e7ce17884))

## [6.2.0](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.1.15...v6.2.0) (2026-04-01)


### Features

* new cli support ([#183](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/183)) ([92c75d7](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/92c75d78caa0b70b1af8a795710d47d299ae4873))
* Retry with exponential backoff when Octopus Deploy is unavailable ([#186](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/186)) ([b643dc1](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/b643dc170b7a89adedcf5a657d782cfe6f5a7f68))

## [6.1.15](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/v6.1.14...v6.1.15) (2024-03-18)


### Bug Fixes

* Corrected build trigger for flowing release notes from release-please ([d174fc8](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/d174fc8593736a1d6cc521b137a4215c25209193))
* Included build information for the package in the build pipeline ([#164](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/164)) ([b4663f0](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/b4663f0e015d8d4b037afcf4105e04a24cadf9a9))
* Removed references to octopus-java-sdk ([dd9f37b](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/dd9f37b4bc397a4c8c8027ab7553dd644842aa12))

## [6.1.14](https://github.com/OctopusDeploy/Octopus-TeamCity/compare/6.1.13...v6.1.14) (2022-07-18)


### Bug Fixes

* Fix embedded binaries, which had become corrupted in `6.1.13` ([#159](https://github.com/OctopusDeploy/Octopus-TeamCity/issues/159)) ([6dae6ee](https://github.com/OctopusDeploy/Octopus-TeamCity/commit/6dae6ee86501217ee2c1648d9618dc5c26dc98c6))
