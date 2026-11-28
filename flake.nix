{
  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-26.11";

  outputs = { nixpkgs, ... }:
    let pkgs = nixpkgs.legacyPackages.x86_64-linux;
    in {
      devShells.x86_64-linux.default = pkgs.mkShell {
        packages = [ pkgs.jdk21 ];
        # ForgeGradle 7 runs its Mavenizer tool on a strict Java 25 toolchain
        JAVA25_HOME = pkgs.jdk25.home;
      };
    };
}
