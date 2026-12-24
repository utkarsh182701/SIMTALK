package com.simtalk.agent.diagnosis;

/** Reviewed advice for a human. These identifiers have no executable handlers. */
public enum CorrectiveAction {
    REVIEW_MESH_QUALITY("Inspect cell volumes, skewness and non-orthogonality in the mesh diagnostics."),
    CHECK_BLOCK_GEOMETRY("Check vertex ordering, block orientation and dimensions against the intended geometry."),
    VERIFY_CASE_LAYOUT("Check the case root, selected time directory, file spelling and read permissions."),
    RESTORE_CONFIGURATION("Compare the missing file with a trusted case for the same solver and OpenFOAM release."),
    MATCH_PATCH_NAMES("Match mesh patch names with boundaryField entries in each initial field."),
    REVIEW_PATCH_TYPES("Check that patch types and field conditions agree at the inlet, outlet and walls."),
    CHECK_RESIDUALS("Locate the first growing residual and compare it with continuity errors and mass balance."),
    REVIEW_RELAXATION("Review the steady solver's relaxation factors against a validated case."),
    CHECK_INITIAL_FIELDS("Check initial values, dimensions and fluid properties for invalid or non-finite values."),
    REVIEW_TIME_STEP("For transient cases, compare the local Courant number and time step with the scheme's limits."),
    REQUEST_MANUAL_REVIEW("Stop using this result. Have the simulation owner review the case before any retry.");

    private final String description;

    CorrectiveAction(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
