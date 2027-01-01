package net.warsmash.lan.transport;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.UnknownHostException;
import java.util.Collection;
import java.util.regex.Pattern;

/**
 * Addresses of other machines as the messages carry them. Over IPv6 players reach each other by the addresses every
 * interface gives itself on its own network (fe80::), which also need the name of an interface. That name means
 * something on the own machine only, so it is left out of what is told and put in again by whoever connects.
 */
public final class LanAddress {
	private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
	private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]*:[0-9a-fA-F:.]*(%[\\w.\\-]+)?");

	private LanAddress() {
	}

	/** The address as another machine can use it. */
	public static String text(final InetAddress address) {
		final String text = address.getHostAddress();
		final int scope = text.indexOf('%');
		return scope < 0 ? text : text.substring(0, scope);
	}

	/**
	 * The address a text made by {@link #text} or typed by a player stands for; null when it is none (a name is not
	 * looked up).
	 *
	 * @param near an address of the network it is on, or null
	 * @param network this machine's networks, or null
	 */
	public static InetAddress of(final String text, final InetAddress near, final LanNetwork network) {
		if (text == null) {
			return null;
		}
		if (IPV4.matcher(text).matches()) {
			final byte[] bytes = new byte[4];
			final String[] parts = text.split("\\.");
			for (int i = 0; i < 4; i++) {
				final int value = Integer.parseInt(parts[i]);
				if (value > 255) {
					return null;
				}
				bytes[i] = (byte) value;
			}
			try {
				return InetAddress.getByAddress(bytes);
			}
			catch (final UnknownHostException e) {
				return null;
			}
		}
		if (!IPV6.matcher(text).matches()) {
			return null;
		}
		final InetAddress address;
		try {
			address = InetAddress.getByName(text);
		}
		catch (final UnknownHostException e) {
			// also an interface this machine has not
			return null;
		}
		if (!needsInterface(address)) {
			return address;
		}
		if (near instanceof Inet6Address && hasInterface((Inet6Address) near)) {
			return on((Inet6Address) near, address);
		}
		if (network != null) {
			for (final InetAddress own : network.localAddresses()) {
				if (own instanceof Inet6Address && hasInterface((Inet6Address) own)) {
					return on((Inet6Address) own, address);
				}
			}
		}
		return address;
	}

	/** Whether it is an address of one link only, and does not say of which. */
	private static boolean needsInterface(final InetAddress address) {
		return address instanceof Inet6Address && address.isLinkLocalAddress() && !hasInterface((Inet6Address) address);
	}

	private static boolean hasInterface(final Inet6Address address) {
		return address.getScopeId() != 0 || address.getScopedInterface() != null;
	}

	/** The address at the interface {@code own} is at. */
	private static InetAddress on(final Inet6Address own, final InetAddress address) {
		try {
			final NetworkInterface at = own.getScopedInterface();
			return at != null ? Inet6Address.getByAddress(null, address.getAddress(), at)
					: Inet6Address.getByAddress(null, address.getAddress(), own.getScopeId());
		}
		catch (final UnknownHostException e) {
			// the interface has no such address any more
			return address;
		}
	}

	/**
	 * The address an interface plays at over IPv6, or null. A link of its own is not enough: systems keep interfaces
	 * with nothing but such an address that lead to no network (Wi-Fi Direct, tunnels of the system).
	 */
	public static InetAddress linkOf(final Collection<InetAddress> ofInterface) {
		InetAddress link = null;
		boolean network = false;
		for (final InetAddress a : ofInterface) {
			if (!(a instanceof Inet6Address) || a.isLoopbackAddress() || a.isMulticastAddress()) {
				continue;
			}
			if (!a.isLinkLocalAddress()) {
				network = true;
			}
			else if (link == null) {
				link = a;
			}
		}
		return network ? link : null;
	}

	/** Where a datagram goes that all machines on the link of this address hear, which no router passes on. */
	public static InetAddress everybodyAt(final InetAddress link) {
		final byte[] all = new byte[16];
		all[0] = (byte) 0xFF;
		all[1] = 2;
		all[15] = 1;
		try {
			return on((Inet6Address) link, InetAddress.getByAddress(all));
		}
		catch (final UnknownHostException e) {
			throw new IllegalStateException(e);
		}
	}

	static boolean isIPv6(final InetAddress address) {
		return !(address instanceof Inet4Address);
	}

	/** "192.168.1.40:6112" or "[fe80::1]:6112". */
	public static String withPort(final InetAddress address, final int port) {
		final String text = text(address);
		return isIPv6(address) ? "[" + text + "]:" + port : text + ":" + port;
	}
}
