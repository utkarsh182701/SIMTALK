# Missing configuration file or case dictionary

A file lookup error may indicate the wrong case directory, a missing file,
a spelling mismatch or insufficient read access. Check the path in the first
fatal message against the intended case and the selected time directory.

Typical system dictionaries include controlDict, fvSchemes and fvSolution.
The constant directory holds physical properties and mesh data. Initial
fields such as U and p normally live in the starting time directory.
Compare missing inputs with the reviewed template for the same solver and
OpenFOAM version. An empty replacement cannot provide the required entries.

## References

- [OpenFOAM v2312, Case structure](https://doc.openfoam.com/2312/fundamentals/case-structure/)
- [OpenFOAM v2312, File lookup diagnostics](https://api.openfoam.com/2312/uncollatedFileOperation_8C_source.html)
