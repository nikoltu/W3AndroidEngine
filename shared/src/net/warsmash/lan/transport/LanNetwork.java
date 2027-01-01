package net.warsmash.lan.transport;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.channels.DatagramChannel;
import java.nio.channels.SocketChannel;
import java.util.Collections;
import java.util.List;

import net.warsmash.lan.protocol.LanProtocol;

/** What the platform contributes to LAN play: addresses, reachability and the power/radio locks that keep a session alive. */
public interface LanNetwork {
	boolean isNetworkAvailable();

	/** Own site-local addresses, and of a network with IPv6 those of the link, for display and for telling other participants where to reach this one. */
	List<InetAddress> localAddresses();

	/** Destinations for discovery datagrams (limited broadcast plus the broadcast address of every interface, IPv6's too). */
	List<InetAddress> broadcastAddresses();

	/** The port games are announced and searched on. */
	default int discoveryPort() {
		return LanProtocol.DEFAULT_PORT;
	}

	/**
	 * Changes whenever the networks the phone is on change (Wi-Fi switch, VPN up or down). Sockets opened earlier keep
	 * the old network, so whoever holds one compares this with the value it was opened under and reopens it.
	 */
	default int networkRevision() {
		return 0;
	}

	/**
	 * Where a router of the network this machine is on answers, if only by refusing: from an answer a machine that hears
	 * nobody else knows that its own link works. Empty where the platform does not tell the router.
	 */
	default List<InetSocketAddress> routers() {
		return Collections.emptyList();
	}

	/**
	 * Ties a socket, before it is connected, to the network its peer is on, where the system would choose the way by
	 * other rules. Without a network it could take now it throws.
	 */
	default void bind(final SocketChannel channel, final InetAddress peer) throws IOException {
	}

	/** The same for datagrams; the peer is null for a socket that sends to everybody. */
	default void bind(final DatagramChannel channel, final InetAddress peer) throws IOException {
	}

	/**
	 * Ties another socket that sends to everybody to the next of the networks the one without a peer does not reach:
	 * one network with the internet, or a VPN, takes what the system is left to send. False when there is no such
	 * network left.
	 */
	default boolean bindAlso(final DatagramChannel channel, final int next) throws IOException {
		return false;
	}

	/** Whether there are such networks, so that it takes {@link #bind} with the peer to reach each of the players. */
	default boolean hasSeveralWays() {
		return false;
	}

	/** Whether this machine has a VPN up, which can keep it from the players in its own network. */
	default boolean hasVpn() {
		return false;
	}

	/** Whether the address is one of this machine's own now. */
	default boolean isThisMachine(final InetAddress address) {
		try {
			return NetworkInterface.getByInetAddress(address) != null;
		}
		catch (final SocketException e) {
			return false;
		}
	}

	/** Held while searching or announcing (Android MulticastLock). */
	void acquireDiscoveryLock();

	void releaseDiscoveryLock();

	/** Held from lobby to the end of the session (Android WifiLock and foreground service). */
	void acquireSessionLock();

	void releaseSessionLock();
}
