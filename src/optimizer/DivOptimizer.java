package optimizer;

/**
 * 除法优化器
 * 将除以常数的除法运算优化为乘法和移位操作
 * 
 * 基于论文"Division by Invariant Integers using Multiplication"的算法
 * 以及 Hacker's Delight 书中的实现
 * 
 * 核心公式：
 * quotient = n / d = (n * m) >> (N + l)
 * 
 * 其中：
 * - N = 32（MIPS机器字长）
 * - m = multiplier（乘法因子，无符号）
 * - l = shift（额外移位量）
 * 
 * 对于有符号除法，还需要处理负数的情况：
 * - 当被除数为负时，需要调整结果（向零取整而非向负无穷取整）
 */
public class DivOptimizer {
    
    private static final int N = 32;  // 机器字长
    
    /**
     * 除法优化参数
     */
    public static class DivMagic {
        public final long multiplier;  // 乘法因子 m（无符号 32 位，存为 long）
        public final int shift;        // 移位量（右移 HI 寄存器的位数）
        public final boolean needAdd;  // 是否需要加上被除数（当 m >= 2^31 时需要）
        public final int divisor;      // 原除数（绝对值）
        
        public DivMagic(long multiplier, int shift, boolean needAdd, int divisor) {
            this.multiplier = multiplier;
            this.shift = shift;
            this.needAdd = needAdd;
            this.divisor = divisor;
        }
        
        @Override
        public String toString() {
            return String.format("DivMagic{m=0x%08X (%d), shift=%d, needAdd=%b, divisor=%d}", 
                    multiplier, multiplier, shift, needAdd, divisor);
        }
    }
    
    /**
     * 计算有符号除法的魔数
     * 对于 n / d，返回优化参数
     * 
     * @param divisor 除数（必须是非零常数）
     * @return 优化参数，如果无法优化则返回 null
     */
    public static DivMagic computeSignedMagic(int divisor) {
        // 不优化除以 0、1、-1 的情况
        if (divisor == 0 || divisor == 1 || divisor == -1) {
            return null;
        }
        
        // 处理负除数：|n / -d| = |n / d|，符号单独处理
        int absDivisor = divisor < 0 ? -divisor : divisor;
        
        return computeMagicSigned(absDivisor);
    }
    
    /**
     * 使用 Hacker's Delight 算法计算有符号除法的魔数
     * 这个算法计算的是：q = (n * M) >> (32 + s)
     * 其中 M 可能超过 2^31，需要特殊处理
     */
    private static DivMagic computeMagicSigned(int d) {
        if (d <= 1) {
            return null;
        }
        
        int ad = d;
        // 2^31
        long two31 = 1L << 31;
        
        // t = 2^31
        long t = two31;
        
        // nc = floor((2^31 - 1 - rem(2^31, d)) / d) * d
        // anc = |nc| = t - 1 - (t - 1) % ad = t - 1 - rem(t - 1, ad)
        long anc = t - 1 - ((t - 1) % ad);
        
        int p = 31;  // 初始化 p
        long q1 = two31 / anc;         // q1 = 2^p / |nc|
        long r1 = two31 - q1 * anc;    // r1 = rem(2^p, |nc|)
        long q2 = two31 / ad;          // q2 = 2^p / |d|
        long r2 = two31 - q2 * ad;     // r2 = rem(2^p, |d|)
        
        long delta;
        
        do {
            p = p + 1;
            q1 = 2 * q1;           // 更新 q1 = 2^p / |nc|
            r1 = 2 * r1;           // 更新 r1 = rem(2^p, |nc|)
            if (r1 >= anc) {       // 处理进位
                q1 = q1 + 1;
                r1 = r1 - anc;
            }
            q2 = 2 * q2;           // 更新 q2 = 2^p / |d|
            r2 = 2 * r2;           // 更新 r2 = rem(2^p, |d|)
            if (r2 >= ad) {        // 处理进位
                q2 = q2 + 1;
                r2 = r2 - ad;
            }
            delta = ad - r2;
        } while (q1 < delta || (q1 == delta && r1 == 0));
        
        long m = q2 + 1;
        int s = p - N;  // p - 32
        
        // 判断是否需要 add 操作
        // 如果 m >= 2^31，则需要使用 add 技巧
        boolean needAdd = (m >= two31);
        
        // m 需要存为无符号 32 位（可能超过 Integer.MAX_VALUE）
        // 使用 long 的低 32 位
        long mUnsigned = m & 0xFFFFFFFFL;
        
        return new DivMagic(mUnsigned, s, needAdd, d);
    }
    
    /**
     * 判断是否值得优化
     * div 指令在 MIPS 中需要较多周期，所以通常值得优化
     */
    public static boolean isWorthOptimizing(int divisor) {
        // 不优化特殊情况
        if (divisor == 0 || divisor == 1 || divisor == -1) {
            return false;
        }
        
        return computeSignedMagic(divisor) != null;
    }
    
    /**
     * 检查除数是否为 2 的幂
     */
    public static boolean isPowerOfTwo(int n) {
        return n > 0 && (n & (n - 1)) == 0;
    }
    
    /**
     * 获取 2 的幂次方的指数
     */
    public static int getPowerOfTwo(int n) {
        if (!isPowerOfTwo(n)) {
            return -1;
        }
        return Integer.numberOfTrailingZeros(n);
    }
}
