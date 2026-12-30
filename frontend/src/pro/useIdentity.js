import { useState, useEffect } from "react";
import { call } from "./api";
export function useOptions() {
  const [value, set] = useState(null);
  useEffect(() => {
    let active = true;
    call("auth/options")
      .then((data) => {
        if (active) set(data);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, []);
  return value;
}
