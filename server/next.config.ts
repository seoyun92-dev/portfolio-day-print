import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  output: "standalone", // Docker 로 올릴 때 필요한 것만 묶음
  /* config options here */
  cacheComponents: true,
  partialPrefetching: true,
};

export default nextConfig;
