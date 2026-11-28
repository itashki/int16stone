{
  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-26.11";

  outputs = { nixpkgs, ... }:
    let pkgs = nixpkgs.legacyPackages.x86_64-linux;
    in {
      devShells.x86_64-linux.default = pkgs.mkShell {
        # model and texture editors, launched with `nix develop -c blockbench` / `nix develop -c pixelorama`
        packages = [ pkgs.jdk21 pkgs.jdk8 pkgs.blockbench pkgs.pixelorama ];
        # ForgeGradle 7 runs its Mavenizer tool on a strict Java 25 toolchain
        JAVA25_HOME = pkgs.jdk25.home;
        # ForgeGradle's SlimeLauncher (runClient) needs a Java 8 toolchain
        JAVA8_HOME = pkgs.jdk8.home;
        # LWJGL dlopens these when `./gradlew runClient` starts the game; same set as nixpkgs' prismlauncher wrapper, and /run/opengl-driver/lib holds the NixOS GPU drivers
        LD_LIBRARY_PATH = "/run/opengl-driver/lib:" + pkgs.lib.makeLibraryPath (with pkgs; [ (lib.getLib stdenv.cc.cc) libGL libx11 libxcursor libxext libxrandr libxxf86vm libpulseaudio alsa-lib udev flite ]);
      };
    };
}
