emitModule
├─ collectBuiltins
├─ emitMacros
├─ emitDataSection
└─ emitTextSection

emitFunction
├─ allocate registers
├─ emitPrologue
├─ saveArguments
├─ emitBasicBlock*
└─ emitEpilogue (via ReturnInst)

emitBasicBlock
└─ emitInstruction*