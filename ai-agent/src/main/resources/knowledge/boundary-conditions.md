# OpenFOAM boundary conditions

For the planned incompressible case with one-way flow, a velocity inlet
uses fixedValue for U and zeroGradient for p. A pressure outlet uses
fixedValue for reference pressure p and zeroGradient for velocity U.
An outlet with reverse flow may need a different boundary condition.

On stationary solid walls, noSlip fixes velocity to zero. This wall
condition is independent of the mean inlet velocity. For an axisymmetric
wedge mesh the two wedge patches must be paired, with one cell across
the angular direction.

## References

- [OpenFOAM v2312, Common combinations](https://doc.openfoam.com/2312/tools/processing/boundary-conditions/common-combinations/)
- [OpenFOAM v2312, noSlip](https://doc.openfoam.com/2312/tools/processing/boundary-conditions/rtm/derived/wall/noSlip/)
- [OpenFOAM v2306, Wedge](https://doc.openfoam.com/2306/tools/processing/boundary-conditions/rtm/constraint/wedge/)
