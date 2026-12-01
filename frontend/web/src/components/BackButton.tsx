import { ArrowLeft } from 'lucide-react';
import { useLocation, useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';

/**
 * The ← at the top left of every customer screen but Início. By default it goes back in the
 * history or, when the app has no history yet (the first address opened), to Início. A screen
 * with steps passes its own `onBack`.
 */
export function BackButton({
  label = 'Voltar',
  onBack,
  disabled = false,
}: {
  label?: string;
  onBack?: () => void;
  disabled?: boolean;
}) {
  const navigate = useNavigate();
  const { key } = useLocation();
  const back = () => {
    if (onBack) onBack();
    // The first entry of the app's history has the key "default": there is nothing to go back to.
    else if (key === 'default') void navigate('/inicio');
    else void navigate(-1);
  };
  return (
    <Button
      type="button"
      variant="ghost"
      size="icon"
      aria-label={label}
      disabled={disabled}
      onClick={back}
      className="-ml-2 size-11 self-start rounded-full"
    >
      <ArrowLeft aria-hidden="true" className="size-5" />
    </Button>
  );
}
