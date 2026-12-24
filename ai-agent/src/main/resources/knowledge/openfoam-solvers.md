# OpenFOAM solvers for incompressible flow

In OpenCFD OpenFOAM v2312, simpleFoam uses the SIMPLE algorithm for steady
incompressible flow. The planned SimTalk case uses laminar transport.
For transient problems, icoFoam uses PISO for incompressible laminar flow
and pimpleFoam uses PIMPLE for time-dependent incompressible simulations.
These transient cases fall outside SimTalk's steady model.

For these solvers, U is velocity and p is kinematic pressure. At constant
density, multiplying the difference in p by density gives a pressure drop in Pa.

## References

- [OpenFOAM v2312, simpleFoam](https://doc.openfoam.com/2312/tools/processing/solvers/rtm/incompressible/simpleFoam/)
- [OpenFOAM v2312, icoFoam](https://doc.openfoam.com/2312/tools/processing/solvers/rtm/incompressible/icoFoam/)
- [OpenFOAM v2312, pimpleFoam](https://api.openfoam.com/2312/pimpleFoam_8C.html)
