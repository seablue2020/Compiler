package backend;

import llvm.Value;

public class LiveInterval implements Comparable<LiveInterval> {
    // 活跃区间类
    public Value value;
    public int start;
    public int end;
    public String assignedReg; // 分配的寄存器，null表示溢出到栈
    public int spillOffset;    // 溢出到栈的偏移量
    public boolean crossesCall; // 是否跨越函数调用

    public LiveInterval(Value value, int start, int end) {
        this.value = value;
        this.start = start;
        this.end = end;
        this.assignedReg = null;
        this.spillOffset = -1;
        this.crossesCall = false;
    }

    @Override
    public int compareTo(LiveInterval other) {
        return Integer.compare(this.start, other.start);
    }

    @Override
    public String toString() {
        return value.getName() + ": [" + start + ", " + end + "] -> " +
                (assignedReg != null ? assignedReg : "spill@" + spillOffset);
    }
}