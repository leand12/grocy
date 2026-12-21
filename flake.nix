{
  description = "Ambiente de desenvolvimento: JDK 25, PostgreSQL 18, Node.js, Binaryen e o Android SDK";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { nixpkgs, ... }:
    let
      systems = [ "x86_64-linux" "aarch64-linux" ];
      forAllSystems = f: nixpkgs.lib.genAttrs systems (system: f (import nixpkgs {
        inherit system;
        # O Android SDK não é software livre e tem licença própria, aceite pelo dono do projeto.
        config = {
          allowUnfree = true;
          android_sdk.accept_license = true;
        };
      }));
      # Têm de bater com compileSdk e buildToolsVersion em gradle/libs.versions.toml.
      androidPlatform = "37.1";
      buildTools = "36.0.0";
    in
    {
      devShells = forAllSystems (pkgs:
        let
          # A Google só publica as ferramentas do SDK para x86_64; noutros sistemas fica só o servidor.
          withAndroid = pkgs.stdenv.hostPlatform.isx86_64;
          android = pkgs.androidenv.composeAndroidPackages {
            platformVersions = [ androidPlatform ];
            buildToolsVersions = [ buildTools ];
            includeEmulator = false;
            includeSources = false;
            includeNDK = false;
          };
          sdk = "${android.androidsdk}/libexec/android-sdk";
        in
        {
          # O Gradle usa o JDK do JAVA_HOME; o build usa initdb e pg_ctl do PATH, e o Kotlin/Wasm usa o node e o wasm-opt do PATH.
          default = pkgs.mkShell ({
            packages = [ pkgs.jdk25 pkgs.postgresql_18 pkgs.nodejs pkgs.binaryen ]
              ++ pkgs.lib.optionals withAndroid [ android.platform-tools ];
            JAVA_HOME = pkgs.jdk25.home;
          } // pkgs.lib.optionalAttrs withAndroid {
            ANDROID_HOME = sdk;
            # A variável antiga, se vier de fora (os runners do GitHub trazem outro SDK), tem de apontar para o
            # mesmo sítio: com caminhos diferentes, o AGP recusa-se a escolher.
            ANDROID_SDK_ROOT = sdk;
            # O aapt2 que o AGP descarrega do Maven não corre no NixOS; usa-se o do SDK.
            GRADLE_OPTS = "-Dorg.gradle.project.android.aapt2FromMavenOverride=${sdk}/build-tools/${buildTools}/aapt2";
          });
        });
    };
}
