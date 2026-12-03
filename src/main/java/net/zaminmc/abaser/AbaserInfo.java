package net.zaminmc.abaser;

/**
 * Build-visible constants for Abaser.
 *
 * VERSION is the single source of truth for the mod version:
 *  - build.gradle reads this literal as the default -PmodVersion;
 *  - release tags (-PmodVersion from CI) are checked against it (checkVersionSync);
 *  - update it in the same commit that cuts a new release line.
 * Prerelease suffixes (-SNAPSHOT, -rc.N, -beta.N) share the base semver.
 */
public final class AbaserInfo {

    public static final String MOD_ID = "abaser";
    public static final String NAME = "Abaser";
    public static final String VERSION = "2.1-dev.17";
    public static final String MCVERSIONS = "1.8.9";
    public static final String AUTHORS = "Abasing, Zamin";
    public static final String CREDITS = "Abasing and Zamin";
    public static final String URL = "https://github.com/Abasing/Abaser";

    private AbaserInfo() {
    }
}
