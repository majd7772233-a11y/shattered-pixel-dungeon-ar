package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Copy/paste LAN invitation. The one-use ticket is never transmitted by the LAN protocol itself;
 * this value is shared out-of-band by the host and parsed locally by the guest.
 */
public final class LanRoomInvitation {

    public static final String PREFIX = "SPD-LAN-INVITE-1";
    private static final int MAX_ADDRESSES = 8;
    private static final int MAX_INVITATION_LENGTH = 1024;

    public static final class Endpoint {
        private final String host;
        private final int port;

        private Endpoint(String host, int port) {
            this.host = host;
            this.port = port;
        }

        public String getHost() { return host; }
        public int getPort() { return port; }
    }

    public static final class Parsed {
        private final List<Endpoint> endpoints;
        private final String ticket;

        private Parsed(List<Endpoint> endpoints, String ticket) {
            this.endpoints = Collections.unmodifiableList(new ArrayList<>(endpoints));
            this.ticket = ticket;
        }

        public List<Endpoint> getEndpoints() { return endpoints; }
        public String getTicket() { return ticket; }
        public Endpoint getPreferredEndpoint() { return endpoints.get(0); }
    }

    private LanRoomInvitation() { }

    /**
     * Encodes all usable host IPv4 addresses and one one-use ticket into a pasteable value.
     * Format: SPD-LAN-INVITE-1|192.168.1.4:8990,10.0.0.2:8990|ticket
     */
    public static String create(List<String> hostAddresses, int port, String ticket) {
        if (port < 1 || port > 65535) throw new IllegalArgumentException("LAN_INVITATION_PORT_INVALID");
        if (!isValidTicket(ticket)) throw new IllegalArgumentException("LAN_INVITATION_TICKET_INVALID");
        if (hostAddresses == null) throw new IllegalArgumentException("LAN_INVITATION_ADDRESSES_REQUIRED");

        Set<String> endpoints = new LinkedHashSet<>();
        for (String address : hostAddresses) {
            if (isValidIPv4(address)) {
                endpoints.add(address.trim() + ":" + port);
                if (endpoints.size() > MAX_ADDRESSES) {
                    throw new IllegalArgumentException("LAN_INVITATION_TOO_MANY_ADDRESSES");
                }
            }
        }
        if (endpoints.isEmpty()) throw new IllegalArgumentException("LAN_INVITATION_ADDRESSES_REQUIRED");

        StringBuilder encoded = new StringBuilder(PREFIX).append('|');
        boolean first = true;
        for (String endpoint : endpoints) {
            if (!first) encoded.append(',');
            encoded.append(endpoint);
            first = false;
        }
        encoded.append('|').append(ticket);
        if (encoded.length() > MAX_INVITATION_LENGTH) {
            throw new IllegalArgumentException("LAN_INVITATION_TOO_LARGE");
        }
        return encoded.toString();
    }

    /** Returns null for any malformed, oversized or unsupported invitation. */
    public static Parsed parse(String invitation) {
        if (invitation == null) return null;
        String value = invitation.trim();
        if (value.isEmpty() || value.length() > MAX_INVITATION_LENGTH) return null;

        String[] fields = value.split("\\|", -1);
        if (fields.length != 3 || !PREFIX.equals(fields[0]) || !isValidTicket(fields[2])) return null;

        String[] rawEndpoints = fields[1].split(",", -1);
        if (rawEndpoints.length < 1 || rawEndpoints.length > MAX_ADDRESSES) return null;
        List<Endpoint> endpoints = new ArrayList<>();
        for (String rawEndpoint : rawEndpoints) {
            int separator = rawEndpoint.lastIndexOf(':');
            if (separator <= 0 || separator == rawEndpoint.length() - 1
                    || rawEndpoint.indexOf(':') != separator) return null;
            String host = rawEndpoint.substring(0, separator);
            String rawPort = rawEndpoint.substring(separator + 1);
            if (!isValidIPv4(host) || !rawPort.matches("[0-9]{1,5}")) return null;
            try {
                int port = Integer.parseInt(rawPort);
                if (port < 1 || port > 65535) return null;
                endpoints.add(new Endpoint(host, port));
            } catch (NumberFormatException malformedPort) {
                return null;
            }
        }
        return new Parsed(endpoints, fields[2]);
    }

    public static boolean isValidTicket(String ticket) {
        return ticket != null && ticket.matches("[A-Za-z0-9_-]{40,128}");
    }

    private static boolean isValidIPv4(String address) {
        if (address == null) return false;
        String[] parts = address.trim().split("\\.", -1);
        if (parts.length != 4) return false;
        for (String part : parts) {
            if (part.isEmpty() || !part.matches("[0-9]{1,3}")) return false;
            try {
                int octet = Integer.parseInt(part);
                if (octet < 0 || octet > 255) return false;
            } catch (NumberFormatException malformedOctet) {
                return false;
            }
        }
        return true;
    }
}