package com.royalshield.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royalshield.app.R

enum class RoyalGoldButtonStyle {
    PILL,       // Oval rounded pill button
    SQUARE      // Rounded square (10.dp corner)
}

@Composable
fun RoyalGoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: RoyalGoldButtonStyle = RoyalGoldButtonStyle.PILL,
    height: Dp = 52.dp,
    enabled: Boolean = true,
    fontSize: Int = 14,
    textColor: Color = Color.Black,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    isLoading: Boolean = false
) {
    val cornerShape = if (style == RoyalGoldButtonStyle.PILL) RoundedCornerShape(height / 2) else RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .height(height)
            .clip(cornerShape)
            .clickable(enabled = enabled && !isLoading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.btn_gold_style),
            contentDescription = text,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )

        if (isLoading) {
            androidx.compose.material3.CircularProgressIndicator(
                color = textColor,
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                if (icon != null) {
                    androidx.compose.material3.Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text.uppercase(),
                    color = textColor,
                    fontWeight = FontWeight.Black,
                    fontSize = fontSize.sp,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}
