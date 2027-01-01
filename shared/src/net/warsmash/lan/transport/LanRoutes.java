package net.warsmash.lan.transport;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * The networks a phone is on, as its system names them, and which of them leads to the other players. The system sends
 * what is not tied to a network over the one that has the internet, which is mobile data while the Wi-Fi has none.
 *
 * @param <N> the system's own object for a network
 */
public final class LanRoutes<N> {
	/** Android's name for the second interface of a mobile network that only knows IPv6. */
	private static final String STACKED = "v4-";

	private static final class Route<N> {
		final N network;
		final String interfaceName;
		final boolean mobile;
		final boolean vpn;
		/** The machine's own addresses there with the length of their prefix. */
		final Map<InetAddress, Integer> addresses;

		Route(final N network, final String interfaceName, final boolean mobile, final boolean vpn,
				final Map<InetAddress, Integer> addresses) {
			this.network = network;
			this.interfaceName = interfaceName;
			this.mobile = mobile;
			this.vpn = vpn;
			this.addresses = addresses;
		}
	}

	private final List<Route<N>> routes = new ArrayList<Route<N>>();

	/**
	 * @param mobile whether it is mobile data; a VPN is none, whatever it runs over
	 */
	public void add(final N network, final String interfaceName, final boolean mobile, final boolean vpn,
			final Map<InetAddress, Integer> addresses) {
		this.routes.add(new Route<N>(network, interfaceName, mobile && !vpn, vpn, addresses));
	}

	/** Whether the interface is mobile data: what the system says of it, its name where the system does not know it. */
	public boolean isMobileData(final String interfaceName) {
		boolean mobile = false;
		for (final Route<N> r : this.routes) {
			if (interfaceName.equals(r.interfaceName)) {
				if (!r.mobile) {
					return false;
				}
				mobile = true;
			}
			else if (r.mobile && interfaceName.equals(STACKED + r.interfaceName)) {
				mobile = true;
			}
		}
		return mobile || LanAddressFilter.isMobileData(interfaceName);
	}

	public boolean hasVpn() {
		for (final Route<N> r : this.routes) {
			if (r.vpn) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The network whose subnet the address is in, or null to leave the way to the system: to a guest of this phone's
	 * own hotspot, which is none of its networks, over a VPN and to another subnet it is right.
	 */
	public N to(final InetAddress peer) {
		if (peer.isLinkLocalAddress() && LanAddress.isIPv6(peer)) {
			return toLink();
		}
		Route<N> best = null;
		int bestPrefix = 0;
		for (final Route<N> r : this.routes) {
			for (final Map.Entry<InetAddress, Integer> own : r.addresses.entrySet()) {
				final int prefix = own.getValue();
				if (!r.mobile && prefix > bestPrefix && sameSubnet(own.getKey(), peer, prefix)) {
					best = r;
					bestPrefix = prefix;
				}
			}
		}
		return best == null || best.vpn ? null : best.network;
	}

	/** The networks that need a socket of their own beside the one for everybody, when that is not tied to one. */
	public List<N> besideEverybody(final Collection<InetAddress> own) {
		final List<N> result = new ArrayList<N>();
		if (toEverybody(own) == null) {
			for (final Route<N> r : this.routes) {
				if (!r.mobile && !r.vpn && !r.addresses.isEmpty()) {
					result.add(r.network);
				}
			}
		}
		return result;
	}

	/** Every network has the same subnet of these addresses: where there are two, the interface in the address tells. */
	private N toLink() {
		Route<N> only = null;
		for (final Route<N> r : this.routes) {
			if (!r.mobile && !r.vpn && LanAddress.linkOf(r.addresses.keySet()) != null) {
				if (only != null) {
					return null;
				}
				only = r;
			}
		}
		return only == null ? null : only.network;
	}

	/**
	 * The network for a socket that sends to everybody, or null to leave the way to the system. A socket tied to one
	 * network reaches no other, so it is tied only where the players can be on no other: neither on this phone's own
	 * hotspot, which shows as an address of none of the networks, nor behind a VPN.
	 *
	 * @param own the machine's addresses that may carry LAN play
	 */
	public N toEverybody(final Collection<InetAddress> own) {
		Route<N> only = null;
		final List<InetAddress> known = new ArrayList<InetAddress>();
		for (final Route<N> r : this.routes) {
			known.addAll(r.addresses.keySet());
			if (r.vpn) {
				return null;
			}
			if (!r.mobile && !r.addresses.isEmpty()) {
				if (only != null) {
					return null;
				}
				only = r;
			}
		}
		return only == null || !known.containsAll(own) ? null : only.network;
	}

	private static boolean sameSubnet(final InetAddress a, final InetAddress b, final int prefix) {
		final byte[] one = a.getAddress();
		final byte[] other = b.getAddress();
		if (one.length != other.length || prefix > one.length * 8) {
			return false;
		}
		for (int bit = 0; bit < prefix; bit++) {
			if (((one[bit / 8] ^ other[bit / 8]) & (0x80 >> (bit % 8))) != 0) {
				return false;
			}
		}
		return true;
	}
}
