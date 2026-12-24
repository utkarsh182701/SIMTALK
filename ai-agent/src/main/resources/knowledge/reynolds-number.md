# Reynolds number and flow regime

The dimensionless Reynolds number compares inertia with viscous effects.
For a circular pipe, Re = V D / ν = ρ V D / μ. V is the mean speed, D the
internal diameter, ρ density, μ dynamic viscosity and ν kinematic viscosity.
Pipe length does not enter this ratio.

SimTalk uses a constant water viscosity ν = 1 × 10⁻⁶ m²/s. The application
accepts only steady laminar requests with Re below 2000. This conservative
limit is a software rule. Physical transition to turbulent flow also depends
on disturbances. Explicit transitional and turbulent requests are unsupported.

## References

- [Penn State, J. Cimbala, Pipe flow introduction and critical Reynolds number](https://www.me.psu.edu/cimbala/me320/Lesson_Notes/Fluid_Mechanics_Lesson_08A.pdf)
- [Harvey Mudd College, Mechanical energy balance](https://pages.hmc.edu/spjut/E82/lec/MechanicalEnergyBalance.pdf#page=3)
