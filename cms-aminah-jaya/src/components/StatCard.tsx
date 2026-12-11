import { JSX, Show } from "solid-js";
import { ArrowDownRight, ArrowUpRight } from "lucide-solid";

export interface StatCardProps {
  label: string;
  value: string;
  change?: string;
  icon: any;
  /** Tile tone; omit for the default bone tile. Use butter for one hero per screen. */
  tone?: "butter" | "mint" | "coral";
  class?: string;
  suffix?: JSX.Element;
}

export default function StatCard(props: StatCardProps) {
  const isNegative = () => props.change?.startsWith("-");

  return (
    <div class={`tile kpi ${props.tone ? `tile--${props.tone}` : ""} ${props.class || ""}`}>
      <div class="kpi-top">
        <span class="kpi-icon">
          <props.icon />
        </span>
        <Show when={props.change}>
          <span class={`delta ${isNegative() ? "delta--bad" : "delta--good"}`}>
            <Show when={isNegative()} fallback={<ArrowUpRight />}>
              <ArrowDownRight />
            </Show>
            {props.change}
          </span>
        </Show>
        {props.suffix}
      </div>
      <p class="kpi-value">{props.value}</p>
      <p class="kpi-label">{props.label}</p>
    </div>
  );
}
