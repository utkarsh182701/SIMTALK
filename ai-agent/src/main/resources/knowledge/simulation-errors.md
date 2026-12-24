# Common OpenFOAM simulation errors

When a mesh check fails, inspect checkMesh diagnostics for invalid topology,
cell geometry, skewness and non-orthogonality. A missing patch entry can
indicate a mismatch between mesh patch names and field boundary entries.

Rising residuals, divergence or a floating point exception warrant checking
the first failing field, mesh quality, units, initial values and boundary
conditions. A residual measures an equation imbalance. Convergence alone
does not establish physical accuracy. Compare inlet and outlet mass flow
and check results against a known solution on a refined mesh.

## References

- [OpenFOAM v2412, checkMesh](https://api.openfoam.com/2412/checkMesh_8C.html)
- [OpenFOAM v2312, Residuals](https://doc.openfoam.com/2312/tools/processing/numerics/solvers/residuals/)
- [OpenFOAM v2312, Boundary conditions](https://doc.openfoam.com/2312/tools/processing/boundary-conditions/)
