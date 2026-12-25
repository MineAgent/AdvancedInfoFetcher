import com.example.aif.BlockLookup;
import com.example.aif.InfoEndpoint;
import com.example.aif.InfoProvider;
import com.example.httpd.HttpdProvider;

/**
 * Standalone harness: mounts the info endpoints at {@code /aif} on the real HTTP server with a fake
 * info provider, so the transport layer can be curled without launching Minecraft.
 *
 * <p>Compile only the Minecraft-free classes together with this file (and MGHttpdProvider's API
 * jar):</p>
 * <pre>
 * javac --release 25 -encoding UTF-8 -d /tmp/aif-verify -cp libs/httpdprovider-1.0.jar \
 *   src/main/java/com/example/aif/{InfoProvider,InfoEndpoint,Help,LineBuffer,SoundLog}.java tools/VerifyServer.java
 * java -cp /tmp/aif-verify:libs/httpdprovider-1.0.jar VerifyServer
 * </pre>
 */
public final class VerifyServer {

	static final class FakeProvider implements InfoProvider {
		/** First {@code /msg} returns a transcript, every later one is empty (drain semantics). */
		private boolean messagesDrained;

		/** First {@code /sound} returns a transcript, every later one is empty (drain semantics). */
		private boolean soundsDrained;

		@Override
		public boolean isReady() {
			return true;
		}

		@Override
		public String unavailableReason() {
			return "n/a";
		}

		@Override
		public String messages() {
			if (messagesDrained) {
				return "";
			}
			messagesDrained = true;
			return "[System] [CHAT] Steve加入了游戏\n"
					+ "[CHAT] [Baritone] Baritone settings file not found, resetting.\n"
					+ "[Not Secure] <Steve> hello\n"
					+ "未知的指令, 请检查拼写\n"
					+ "已将游戏模式设置为 创造模式\n";
		}

		@Override
		public String sounds(int windowSeconds) {
			if (soundsDrained) {
				return "";
			}
			soundsDrained = true;
			return "窗口：" + windowSeconds + "s\n"
					+ "方块：被破坏 左 1.25\n"
					+ "苦力怕：嘶~ 中 4.00\n";
		}

		@Override
		public String allSounds(int windowSeconds) {
			// Shares the queue with sounds(): whichever endpoint is read first consumes the backlog.
			if (soundsDrained) {
				return "";
			}
			soundsDrained = true;
			return "窗口：" + windowSeconds + "s\n"
					+ "方块：被破坏 左 1.25\n"
					+ "脚步声 中 0.80\n"
					+ "苦力怕：嘶~ 中 4.00\n";
		}

		@Override
		public String world() {
			return "维度：minecraft:overworld\n"
					+ "时间：6000\n"
					+ "天数：12\n"
					+ "游戏刻：295000\n"
					+ "天气：clear\n";
		}

		@Override
		public String info() {
			return "玩家：FakePlayer\n"
					+ "坐标：-219.53 105.0 112.31\n"
					+ "方块：-220 105 112\n"
					+ "目标方块：minecraft:short_grass\n"
					+ "光照：天空光 15（此方块不发光）\n"
					+ "方位：north\n"
					+ "yaw：-135.2\n"
					+ "pitch：12.4\n"
					+ "选中：1\n"
					+ "生命值：20.0\n"
					+ "饱食度：18\n"
					+ "饱和度：5.0\n"
					+ "氧气值：300\n"
					+ "效果：\n"
					+ "minecraft:haste 2 95\n"
					+ "minecraft:speed 1 无限\n";
		}

		@Override
		public BlockLookup blockAt(int x, int y, int z) {
			if (x == 0 && y == 0 && z == 0) {
				return BlockLookup.noWorld();
			}
			if (y == 1000) {
				return BlockLookup.outOfBounds();
			}
			if (x == 100000) {
				return BlockLookup.chunkNotLoaded();
			}
			if (x == 500) {
				return BlockLookup.failed();
			}
			if (x == 12) {
				return BlockLookup.found("坐标：12 64 -3\n方块：minecraft:air\n"
						+ "光照：天空光 15（此方块不发光）\n");
			}
			if (x == 11) {
				return BlockLookup.found("坐标：11 64 -3\n方块：minecraft:stone\n"
						+ "光照：天空光 15（此方块不发光）\n");
			}
			return BlockLookup.found("坐标：" + x + " " + y + " " + z + "\n方块：minecraft:oak_stairs\n"
					+ "属性：facing=east half=bottom shape=straight waterlogged=false\n"
					+ "光照：14 (方块光 14 / 天空光 0)\n");
		}

		@Override
		public String inventory() {
			return "背包：\n"
					+ "minecraft:diamond_pickaxe 1 耐久：1000/1561\n"
					+ "minecraft:diamond_pickaxe 1 耐久：1561/1561\n"
					+ "minecraft:oak_log 12\n"
					+ "minecraft:stone 64\n"
					+ "副手：\n"
					+ "minecraft:torch 3\n"
					+ "盔甲：\n"
					+ "minecraft:diamond_helmet 1 耐久：300/363\n"
					+ "熔炉：\n"
					+ "类型：minecraft:furnace\n"
					+ "原料：\n"
					+ "minecraft:raw_iron 8\n"
					+ "燃料：\n"
					+ "minecraft:coal 4\n"
					+ "产物：\n"
					+ "空\n"
					+ "燃烧：0.85\n"
					+ "烧炼：0.45\n"
					+ "箱子：\n"
					+ "类型：minecraft:generic_9x6\n"
					+ "容量：54\n"
					+ "1：\n"
					+ "minecraft:stone 64\n"
					+ "40：\n"
					+ "minecraft:diamond 3\n";
		}
	}

	public static void main(String[] args) throws Exception {
		HttpdProvider.register(InfoEndpoint.PREFIX, InfoEndpoint.NAME, InfoEndpoint.ENDPOINTS,
				new InfoEndpoint(new FakeProvider()));
		System.out.println("READY - http://127.0.0.1:3420/aif");
		Thread.sleep(Long.MAX_VALUE);
	}
}
