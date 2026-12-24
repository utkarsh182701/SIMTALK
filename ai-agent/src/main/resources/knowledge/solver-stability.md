# Solver divergence and numerical instability

Growing residuals and non-convergence warrant review of continuity errors,
mesh quality and the initial fields. A single solver iteration with a large
initial residual does not establish divergence. For steady calculations,
compare fvSolution relaxation factors with a validated case. Under-relaxation
limits updates between iterations.

A floating point exception or non-finite value invalidates the affected
result. Find the first failing field and check physical dimensions, invalid
initial values and cell volumes before considering a retry. In transient
calculations, an excessive Courant number warrants review of the time step,
local mesh spacing and the chosen scheme. Stability limits depend on the scheme.

## References

- [OpenFOAM v2312, Residuals](https://doc.openfoam.com/2312/tools/processing/numerics/solvers/residuals/)
- [OpenFOAM v2312, Under-relaxation](https://doc.openfoam.com/2312/tools/processing/numerics/solvers/under-relaxation/)
- [OpenFOAM v2312, Courant number](https://doc.openfoam.com/2312/tools/post-processing/function-objects/field/CourantNo/)
