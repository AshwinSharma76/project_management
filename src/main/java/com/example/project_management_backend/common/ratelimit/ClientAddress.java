package com.example.project_management_backend.common.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.regex.Pattern;

/** Finds out from which internet address a request comes. */
final class ClientAddress {

    /** Only digits, never a name: a name would be looked up on the network. */
    private static final Pattern IP = Pattern.compile("[0-9.]{7,15}|[0-9a-fA-F:.]*:[0-9a-fA-F:.]*");
    /** One customer of a provider has all IPv6 addresses that start with the same 8 bytes. */
    private static final int IPV6_CUSTOMER_BYTES = 8;

    private ClientAddress() {
    }

    /**
     * @param header set by the proxy in front of the application, with the client first. Blank without a proxy:
     *     anybody could send such a header and pretend to be somebody else.
     */
    static String of(HttpServletRequest request, String header) {
        String forwarded = header.isBlank() ? null : request.getHeader(header);
        String address = forwarded == null ? "" : forwarded.split(",", 2)[0].trim();
        return normalize(IP.matcher(address).matches() ? address : request.getRemoteAddr());
    }

    private static String normalize(String address) {
        if (address == null || !address.contains(":") || !IP.matcher(address).matches()) {
            return String.valueOf(address);
        }
        try {
            InetAddress parsed = InetAddress.getByName(address);
            return parsed instanceof Inet6Address
                    ? HexFormat.of().formatHex(Arrays.copyOf(parsed.getAddress(), IPV6_CUSTOMER_BYTES))
                    : parsed.getHostAddress();
        } catch (UnknownHostException e) {
            return address;
        }
    }
}
