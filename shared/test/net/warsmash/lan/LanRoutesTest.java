package net.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.warsmash.lan.transport.LanRoutes;

/** The networks of a phone as the system tells them: a letter stands for the system's object. */
class LanRoutesTest {
	private final LanRoutes<String> routes = new LanRoutes<String>();

	private static InetAddress ip(final String address) throws Exception {
		return InetAddress.getByName(address);
	}

	private static Map<InetAddress, Integer> own(final String address, final int prefix) throws Exception {
		return Collections.singletonMap(ip(address), prefix);
	}

	private void wifi() throws Exception {
		this.routes.add("W", "wlan0", false, false, own("192.168.43.17", 24));
	}

	private void mobile() throws Exception {
		this.routes.add("M", "seth_new0", true, false, own("10.11.12.13", 8));
	}

	@Test
	void theSystemSaysWhatIsMobileAndTheNameOnlyWhereItSaysNothing() throws Exception {
		mobile();
		this.routes.add("E", "rmnet_usb0", false, false, own("192.168.8.2", 24));
		assertTrue(this.routes.isMobileData("seth_new0"));
		assertTrue(this.routes.isMobileData("v4-seth_new0"));
		assertFalse(this.routes.isMobileData("rmnet_usb0"), "the system knows it as Ethernet");
		assertTrue(this.routes.isMobileData("rmnet_data3"), "not told by the system");
		assertFalse(this.routes.isMobileData("ap0"));
	}

	@Test
	void aVpnOverMobileDataIsNoMobileData() throws Exception {
		this.routes.add("V", "tun0", true, true, own("100.64.1.2", 32));
		assertFalse(this.routes.isMobileData("tun0"));
	}

	@Test
	void aPeerWithIPv6OnlyIsReachedOverTheOneNetworkThatHasIt() throws Exception {
		final Map<InetAddress, Integer> own = new java.util.HashMap<InetAddress, Integer>();
		own.put(ip("fe80::1"), 64);
		own.put(ip("2001:db8:1::1"), 64);
		mobile();
		this.routes.add("W", "wlan0", false, false, own);
		assertEquals("W", this.routes.to(ip("fe80::2")));
		assertEquals("W", this.routes.to(ip("2001:db8:1::2")));
		assertNull(this.routes.to(ip("2001:db8:2::2")));
		assertEquals("W", this.routes.toEverybody(Collections.singleton(ip("fe80::1"))));
		this.routes.add("E", "eth0", false, false, own);
		assertNull(this.routes.to(ip("fe80::2")), "its interface tells");
	}

	/** A phone without a Wi-Fi has such interfaces too. */
	@Test
	void anInterfaceWithNothingButAnAddressOfItsOwnIsNoNetwork() throws Exception {
		assertNull(net.warsmash.lan.transport.LanAddress.linkOf(Arrays.asList(ip("fe80::1"))));
		assertNull(net.warsmash.lan.transport.LanAddress.linkOf(Arrays.asList(ip("fd00::1"), ip("192.168.1.2"))));
		assertEquals(ip("fe80::1"),
				net.warsmash.lan.transport.LanAddress.linkOf(Arrays.asList(ip("192.168.1.2"), ip("fd00::1"), ip("fe80::1"))));
	}

	@Test
	void aPeerInTheWiFisSubnetIsReachedOverIt() throws Exception {
		mobile();
		wifi();
		assertEquals("W", this.routes.to(ip("192.168.43.1")));
		assertNull(this.routes.to(ip("192.168.44.1")), "another subnet");
		assertNull(this.routes.to(ip("10.11.12.14")), "a mobile address");
		assertNull(this.routes.to(ip("127.0.0.1")));
		assertNull(this.routes.to(ip("fe80::1")));
	}

	@Test
	void theNarrowerSubnetCountsAndAVpnsIsLeftToTheSystem() throws Exception {
		this.routes.add("A", "eth0", false, false, own("192.168.0.2", 16));
		wifi();
		assertEquals("W", this.routes.to(ip("192.168.43.1")));
		assertEquals("A", this.routes.to(ip("192.168.1.1")));
		this.routes.add("V", "tun0", false, true, own("192.168.43.129", 25));
		assertNull(this.routes.to(ip("192.168.43.130")));
	}

	@Test
	void aSocketForEverybodyIsTiedOnlyWhereAllPlayersAreOnOneNetwork() throws Exception {
		mobile();
		assertNull(this.routes.toEverybody(Collections.<InetAddress>emptyList()));
		wifi();
		assertEquals("W", this.routes.toEverybody(Arrays.asList(ip("192.168.43.17"))));
		assertNull(this.routes.toEverybody(Arrays.asList(ip("192.168.43.17"), ip("192.168.49.1"))), "a hotspot as well");
		this.routes.add("E", "eth0", false, false, own("192.168.1.2", 24));
		assertNull(this.routes.toEverybody(Arrays.asList(ip("192.168.43.17"), ip("192.168.1.2"))));
	}

	@Test
	void besideAVpnASocketForEverybodyIsNotTied() throws Exception {
		wifi();
		this.routes.add("V", "tun0", false, true, own("100.64.1.2", 32));
		assertTrue(this.routes.hasVpn());
		assertNull(this.routes.toEverybody(Arrays.asList(ip("192.168.43.17"))));
	}
}
