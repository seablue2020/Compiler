package llvm.value;

import llvm.User;
import llvm.type.LabelType;
import llvm.instruction.Instruction;

import java.util.ArrayList;
import java.util.List;

public class BasicBlock extends User {
    private final List<Instruction> instructions = new ArrayList<>();

    public BasicBlock(String label) {
        super(LabelType.LABEL, label);
    }

    public void addInstruction(Instruction inst) {
        instructions.add(inst);
    }

    public List<Instruction> getInstructions() {
        return instructions;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append(":\n");
        for (Instruction inst : instructions) {
            sb.append("  ").append(inst.toString()).append("\n");
        }
        return sb.toString();
    }
}
