{
  description = "Ambiente de desenvolvimento: JDK 25 e PostgreSQL 18";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { nixpkgs, ... }:
    let
      systems = [ "x86_64-linux" "aarch64-linux" ];
      forAllSystems = f: nixpkgs.lib.genAttrs systems (system: f nixpkgs.legacyPackages.${system});
    in
    {
      devShells = forAllSystems (pkgs: {
        # O Gradle usa o JDK do JAVA_HOME; o build usa initdb e pg_ctl do PATH.
        default = pkgs.mkShell {
          packages = [ pkgs.jdk25 pkgs.postgresql_18 ];
          JAVA_HOME = pkgs.jdk25.home;
        };
      });
    };
}
