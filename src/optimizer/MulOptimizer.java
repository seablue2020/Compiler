package optimizer;

import java.util.ArrayList;
import java.util.List;

/**
 * 乘法优化器
 * 将乘法运算优化为移位和加减法的组合
 */
public class MulOptimizer {

    /**
     * 乘法优化的代价阈值（mult指令的代价）
     * mult需要2条指令（mult + mflo），代价设为5
     */
    public static final int MUL_COST = 5;

    /**
     * 乘法分解结果
     */
    public static class MulDecomposition {
        // 操作列表：正数表示左移位数后加，负数表示左移位数后减，0表示直接加/减x
        public List<Integer> shifts = new ArrayList<>();
        public List<Boolean> isAdd = new ArrayList<>(); // true表示加，false表示减
        public int cost = 0;

        public void addShiftAdd(int shift) {
            shifts.add(shift);
            isAdd.add(true);
            cost += (shift == 0) ? 1 : 2; // 移位+加法，如果是0则只需加法
        }

        public void addShiftSub(int shift) {
            shifts.add(shift);
            isAdd.add(false);
            cost += (shift == 0) ? 1 : 2;
        }
    }

    /**
     * 判断是否为2的幂
     */
    public static boolean isPowerOfTwo(int n) {
        return n > 0 && (n & (n - 1)) == 0;
    }

    /**
     * 尝试分解乘数为移位和加减法的组合
     * @param multiplier 乘数（必须为正数）
     * @return 分解结果，如果无法优化则返回null
     */
    public static MulDecomposition tryDecompose(int multiplier) {
        // 处理负数：取绝对值分解，调用方负责处理符号
        int n = multiplier < 0 ? -multiplier : multiplier;
        
        MulDecomposition decomp = decomposeMul(n);
        if (decomp != null && decomp.cost < MUL_COST) {
            return decomp;
        }
        return null;
    }

    /**
     * 分解乘数为移位和加减法的组合
     * 使用贪心策略寻找最优分解
     */
    private static MulDecomposition decomposeMul(int n) {
        if (n <= 0) return null;

        // 2的幂次方，直接移位
        if (isPowerOfTwo(n)) {
            MulDecomposition decomp = new MulDecomposition();
            decomp.shifts.add(Integer.numberOfTrailingZeros(n));
            decomp.isAdd.add(true);
            decomp.cost = 1; // 只需一次移位
            return decomp;
        }

        // 尝试 (2^k - 1) 形式：x * 3 = x * 4 - x = (x << 2) - x
        if (isPowerOfTwo(n + 1)) {
            MulDecomposition decomp = new MulDecomposition();
            int shift = Integer.numberOfTrailingZeros(n + 1);
            decomp.addShiftAdd(shift);
            decomp.addShiftSub(0);
            decomp.cost = 2; // 移位 + 减法
            return decomp;
        }

        // 尝试 (2^k + 1) 形式：x * 5 = x * 4 + x = (x << 2) + x
        if (isPowerOfTwo(n - 1)) {
            MulDecomposition decomp = new MulDecomposition();
            int shift = Integer.numberOfTrailingZeros(n - 1);
            decomp.addShiftAdd(shift);
            decomp.addShiftAdd(0);
            decomp.cost = 2; // 移位 + 加法
            return decomp;
        }

        // 尝试 2^k * (2^m + 1) 形式：x * 10 = x * 2 * 5 = (x << 1) * 5 = ((x << 1) << 2) + (x << 1)
        // 即 x * 10 = (x << 3) + (x << 1)
        int trailingZeros = Integer.numberOfTrailingZeros(n);
        if (trailingZeros > 0) {
            int reduced = n >> trailingZeros;
            MulDecomposition innerDecomp = decomposeMul(reduced);
            if (innerDecomp != null) {
                // 将所有移位增加trailingZeros
                MulDecomposition decomp = new MulDecomposition();
                for (int i = 0; i < innerDecomp.shifts.size(); i++) {
                    decomp.shifts.add(innerDecomp.shifts.get(i) + trailingZeros);
                    decomp.isAdd.add(innerDecomp.isAdd.get(i));
                }
                decomp.cost = innerDecomp.cost;
                return decomp;
            }
        }

        // 尝试 (2^k + 2^m) 形式：x * 6 = (x << 2) + (x << 1)
        // 尝试 (2^k - 2^m) 形式：x * 6 也可以是 (x << 3) - (x << 1)
        for (int k = 1; k < 31; k++) {
            int highPart = 1 << k;
            if (highPart > n) break;

            int remainder = n - highPart;
            if (isPowerOfTwo(remainder)) {
                MulDecomposition decomp = new MulDecomposition();
                decomp.addShiftAdd(k);
                decomp.addShiftAdd(Integer.numberOfTrailingZeros(remainder));
                decomp.cost = 3; // 两次移位 + 一次加法
                return decomp;
            }

            remainder = highPart - n;
            if (remainder > 0 && isPowerOfTwo(remainder)) {
                MulDecomposition decomp = new MulDecomposition();
                decomp.addShiftAdd(k);
                decomp.addShiftSub(Integer.numberOfTrailingZeros(remainder));
                decomp.cost = 3;
                return decomp;
            }
        }

        // 尝试 (2^k + 1) * 2^m + 1 等更复杂的形式
        // x * 11 = x * 8 + x * 2 + x = (x << 3) + (x << 1) + x
        int popCount = Integer.bitCount(n);
        if (popCount <= 3) {
            MulDecomposition decomp = new MulDecomposition();
            int temp = n;
            boolean first = true;
            while (temp > 0) {
                int bit = Integer.numberOfTrailingZeros(temp);
                if (first) {
                    decomp.shifts.add(bit);
                    decomp.isAdd.add(true);
                    decomp.cost = (bit == 0) ? 0 : 1;
                    first = false;
                } else {
                    decomp.addShiftAdd(bit);
                }
                temp &= (temp - 1); // 清除最低位的1
            }
            if (decomp.cost < MUL_COST) {
                return decomp;
            }
        }

        // 尝试 2^k - 2^m - 1 形式，例如 x * 13 = x * 16 - x * 2 - x = (x << 4) - (x << 1) - x
        for (int k = 2; k < 31; k++) {
            int highPart = 1 << k;
            if (highPart < n) continue;
            if (highPart > n * 2) break;

            int diff = highPart - n;
            // 检查diff是否可以简单分解
            if (isPowerOfTwo(diff)) {
                MulDecomposition decomp = new MulDecomposition();
                decomp.addShiftAdd(k);
                decomp.addShiftSub(Integer.numberOfTrailingZeros(diff));
                decomp.cost = 3;
                return decomp;
            }
            if (isPowerOfTwo(diff + 1)) {
                // n = 2^k - (2^m - 1) = 2^k - 2^m + 1
                MulDecomposition decomp = new MulDecomposition();
                decomp.addShiftAdd(k);
                decomp.addShiftSub(Integer.numberOfTrailingZeros(diff + 1));
                decomp.addShiftAdd(0);
                decomp.cost = 4;
                if (decomp.cost < MUL_COST) {
                    return decomp;
                }
            }
            if (isPowerOfTwo(diff - 1) && diff > 1) {
                // n = 2^k - (2^m + 1) = 2^k - 2^m - 1
                MulDecomposition decomp = new MulDecomposition();
                decomp.addShiftAdd(k);
                decomp.addShiftSub(Integer.numberOfTrailingZeros(diff - 1));
                decomp.addShiftSub(0);
                decomp.cost = 4;
                if (decomp.cost < MUL_COST) {
                    return decomp;
                }
            }
        }

        return null;
    }
}
