{
  description = "SuperTuxRow: rowing games for the WaterRower S4";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
  };

  outputs =
    { nixpkgs, ... }:
    let
      systems = [
        "x86_64-linux"
        "aarch64-linux"
      ];
      forAllSystems = nixpkgs.lib.genAttrs systems;
    in
    {
      devShells = forAllSystems (
        system:
        let
          pkgs = import nixpkgs {
            inherit system;
            config = {
              allowUnfree = true;
              android_sdk.accept_license = true;
            };
          };
          buildToolsVersion = "35.0.0";
          android = pkgs.androidenv.composeAndroidPackages {
            platformVersions = [ "35" ];
            buildToolsVersions = [ buildToolsVersion ];
            includeEmulator = false;
            includeSystemImages = false;
            includeNDK = false;
          };
          androidHome = "${android.androidsdk}/libexec/android-sdk";
          # An emulator and a system image for trying the app off the tablet, in its own shell
          # (`nix develop .#emulator`) since the image is a large download.
          emulated = pkgs.androidenv.composeAndroidPackages {
            platformVersions = [ "35" ];
            buildToolsVersions = [ buildToolsVersion ];
            includeEmulator = true;
            includeSystemImages = true;
            systemImageTypes = [ "google_apis" ];
            abiVersions = [ (if system == "aarch64-linux" then "arm64-v8a" else "x86_64") ];
            includeNDK = false;
          };
          emulatedHome = "${emulated.androidsdk}/libexec/android-sdk";
        in
        {
          emulator = pkgs.mkShell {
            packages = [
              pkgs.just
              pkgs.android-tools
              emulated.androidsdk
              pkgs.gradle
              pkgs.jdk17
            ];
            ANDROID_HOME = emulatedHome;
            ANDROID_SDK_ROOT = emulatedHome;
            JAVA_HOME = pkgs.jdk17.home;
            GRADLE_OPTS = "-Dorg.gradle.project.android.aapt2FromMavenOverride=${emulatedHome}/build-tools/${buildToolsVersion}/aapt2";
          };
          default = pkgs.mkShell {
            packages = [
              # For the protocol tools in tools/.
              (pkgs.python3.withPackages (ps: [ ps.pyserial ]))
              pkgs.just
              # adb, for the Android tablet.
              pkgs.android-tools
              android.androidsdk
              pkgs.gradle
              pkgs.jdk17
            ];

            ANDROID_HOME = androidHome;
            ANDROID_SDK_ROOT = androidHome;
            JAVA_HOME = pkgs.jdk17.home;
            # Gradle otherwise downloads a generic aapt2 binary, which doesn't run on NixOS.
            GRADLE_OPTS = "-Dorg.gradle.project.android.aapt2FromMavenOverride=${androidHome}/build-tools/${buildToolsVersion}/aapt2";
          };
        }
      );
    };
}
